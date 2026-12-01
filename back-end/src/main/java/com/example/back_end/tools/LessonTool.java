package com.example.back_end.tools;

import com.example.back_end.entity.LessonContent;
import com.example.back_end.rag.LessonPdfProducer;
import com.example.back_end.rag.PdfLoader;
import com.example.back_end.rag.VectorDb;
import com.example.back_end.repository.LessonContentRepository;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class LessonTool {

    private final VectorDb vectorDb;
    private final SqlTool sqlTool;
    private final LessonContentRepository lessonContentRepository;
    private final LessonPdfProducer lessonPdfProducer;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KnowledgeResult {
        private String query;
        private Integer lessonId;
        private String lessonTitle;
        private String chapterTitle;
        private String courseTitle;
        private String courseOverview;
        private String context;
        private int chunksCount;
        private List<Citation> citations;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Citation {
        private String source;
        private Integer page;
        private Double score;
    }

    public Set<String> getActivePdfFileNames(Integer courseId) {
        Set<String> names = new HashSet<>();
        if (courseId == null) return names;
        try {
            for (LessonContent lc : lessonContentRepository.findPdfsByCourseId(courseId)) {
                if (lc.getContentData() != null && !lc.getContentData().isBlank()) {
                    String fileName = lc.getContentData().contains("/")
                            ? lc.getContentData().substring(lc.getContentData().lastIndexOf('/') + 1)
                            : lc.getContentData();
                    names.add(fileName);
                }
            }
        } catch (Exception ex) {
            log.warn("Lỗi lấy danh sách PDF Active của khóa {}: {}", courseId, ex.getMessage());
        }
        return names;
    }

    public void ensureCoursePdfsIndexed(Integer courseId, Integer fallbackLessonId) {
        if (courseId == null) return;
        try {
            List<LessonContent> coursePdfs = lessonContentRepository.findPdfsByCourseId(courseId);
            for (LessonContent lc : coursePdfs) {
                if (lc.getContentData() != null && !lc.getContentData().isBlank()) {
                    String fileName = lc.getContentData().contains("/")
                            ? lc.getContentData().substring(lc.getContentData().lastIndexOf('/') + 1)
                            : lc.getContentData();
                    if (!vectorDb.hasIndexedSourceFile(courseId, fileName)) {
                        File f = lessonPdfProducer.findPdfFile(fileName);
                        if (f != null && f.exists()) {
                            Integer lId = lc.getLesson() != null ? lc.getLesson().getLessonId() : fallbackLessonId;
                            lessonPdfProducer.ingestPdfSync(f, lId, courseId);
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("[Self-Healing RAG] Lỗi khi kiểm tra và nạp PDF khóa học {}: {}", courseId, ex.getMessage());
        }
    }

    public KnowledgeResult retrieveLessonKnowledge(String query, Integer lessonId, Integer courseId, int topK) {
        String lessonTitle = null;
        String chapterTitle = null;
        String courseTitle = null;

        if (lessonId != null) {
            Optional<SqlTool.LessonMetadata> meta = sqlTool.getLessonMetadata(lessonId);
            if (meta.isPresent()) {
                lessonTitle = meta.get().getLessonTitle();
                chapterTitle = meta.get().getChapterTitle();
                courseTitle = meta.get().getCourseTitle();
                if (courseId == null) {
                    courseId = meta.get().getCourseId();
                }
            }
        }

        // Lấy thông tin tổng quan an toàn từ bảng Courses, Users (chỉ tên), Categories, Chapters/Lessons đang mở (đã che toàn bộ ID và dữ liệu ẩn)
        String courseOverview = sqlTool.getSafeCourseOverview(courseId);

        // Self-Healing RAG: Đảm bảo toàn bộ tài liệu PDF đang Active của khóa học đều đã được lập chỉ mục
        ensureCoursePdfsIndexed(courseId, lessonId);

        Set<String> activePdfNames = courseId != null ? getActivePdfFileNames(courseId) : Set.of();

        // Tìm kiếm toàn bộ các đoạn PDF trong cả khóa học (loại bỏ các file PDF/bài/chương đã bị ẩn)
        List<PdfLoader.ChunkItem> rawChunks = vectorDb.searchRelevantChunks(query, null, courseId, topK);
        List<PdfLoader.ChunkItem> chunks = new ArrayList<>();
        if (rawChunks != null) {
            for (PdfLoader.ChunkItem c : rawChunks) {
                if (VectorDb.isGarbageChunk(c.getText())) {
                    continue;
                }
                if (courseId != null && (c.getSourceFile() == null || !activePdfNames.contains(c.getSourceFile()))) {
                    continue;
                }
                chunks.add(c);
            }
        }

        StringBuilder sb = new StringBuilder();
        List<Citation> citations = new ArrayList<>();

        if (!chunks.isEmpty()) {
            int idx = 1;
            for (PdfLoader.ChunkItem c : chunks) {
                String src = c.getSourceFile() != null ? c.getSourceFile() : "Tài liệu khóa học";
                int page = c.getPageNumber() != null ? c.getPageNumber() : 1;
                double score = c.getScore() != null ? c.getScore() : 0.0;

                sb.append(String.format("--- [Tài liệu tham khảo %d] ---\n%s\n\n", idx, c.getText()));
                citations.add(Citation.builder()
                        .source(src)
                        .page(page)
                        .score(score)
                        .build());
                idx++;
            }
        } else {
            sb.append("Chưa tìm thấy đoạn nội dung PDF phù hợp trực tiếp với câu hỏi này.");
        }

        return KnowledgeResult.builder()
                .query(query)
                .lessonId(lessonId)
                .lessonTitle(lessonTitle)
                .chapterTitle(chapterTitle)
                .courseTitle(courseTitle)
                .courseOverview(courseOverview)
                .context(sb.toString().trim())
                .chunksCount(chunks.size())
                .citations(citations)
                .build();
    }
}
