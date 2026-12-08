package com.example.back_end.tools;

import com.example.back_end.rag.PdfLoader;
import com.example.back_end.rag.VectorDb;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class QuizTool {

    private final VectorDb vectorDb;
    private final SqlTool sqlTool;
    private final LessonTool lessonTool;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizContextResult {
        private String questionText;
        private List<String> options;
        private Integer lessonId;
        private Integer courseId;
        private String pdfEvidence;
        private List<PdfLoader.ChunkItem> rawChunks;
        private String dbExplanation;
        private String correctAnswerText;
    }

    public QuizContextResult prepareQuizContext(
            String questionText,
            List<String> options,
            Integer lessonId,
            Integer courseId,
            Integer questionId,
            int topK
    ) {
        String finalQuestion = questionText;
        List<String> finalOptions = options != null ? new ArrayList<>(options) : new ArrayList<>();
        Integer finalLessonId = lessonId;
        String dbExplanation = null;
        String correctAnswerText = null;

        if (questionId != null) {
            Optional<SqlTool.QuizQuestionMetadata> qMeta = sqlTool.getQuizQuestionContext(questionId);
            if (qMeta.isPresent()) {
                SqlTool.QuizQuestionMetadata m = qMeta.get();
                if (finalQuestion == null || finalQuestion.isBlank()) {
                    finalQuestion = m.getQuestionText();
                }
                if (finalOptions.isEmpty() && m.getAnswers() != null) {
                    for (SqlTool.AnswerItem a : m.getAnswers()) {
                        finalOptions.add(a.getContent());
                    }
                }
                if (m.getAnswers() != null) {
                    for (SqlTool.AnswerItem a : m.getAnswers()) {
                        if (Boolean.TRUE.equals(a.getIsCorrect())) {
                            correctAnswerText = a.getContent();
                        }
                    }
                }
                if (m.getExplanation() != null && !m.getExplanation().isBlank()) {
                    dbExplanation = m.getExplanation().trim();
                }
                if (finalLessonId == null) {
                    finalLessonId = m.getLessonId();
                }
            }
        }

        if (courseId == null && finalLessonId != null) {
            Optional<SqlTool.LessonMetadata> lMeta = sqlTool.getLessonMetadata(finalLessonId);
            if (lMeta.isPresent()) {
                courseId = lMeta.get().getCourseId();
            }
        }
        lessonTool.ensureCoursePdfsIndexed(courseId, finalLessonId);

        StringBuilder searchStr = new StringBuilder(finalQuestion != null ? finalQuestion : "");
        for (String opt : finalOptions) {
            searchStr.append(" ").append(opt);
        }

        Set<String> activePdfNames = courseId != null ? lessonTool.getActivePdfFileNames(courseId) : Set.of();

        List<PdfLoader.ChunkItem> rawChunks = vectorDb.searchRelevantChunks(searchStr.toString(), finalLessonId, courseId, topK);
        if ((rawChunks == null || rawChunks.isEmpty()) && courseId != null) {
            rawChunks = vectorDb.searchRelevantChunks(searchStr.toString(), null, courseId, topK);
        }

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

        StringBuilder evidence = new StringBuilder();
        if (!chunks.isEmpty()) {
            for (PdfLoader.ChunkItem c : chunks) {
                evidence.append(String.format("[Trang %d - %s]: %s\n\n",
                        c.getPageNumber() != null ? c.getPageNumber() : 1,
                        c.getSourceFile() != null ? c.getSourceFile() : "PDF bài học",
                        c.getText()));
            }
        } else {
            evidence.append("Không có trích đoạn PDF khớp trực tiếp trong bài học này.");
        }

        return QuizContextResult.builder()
                .questionText(finalQuestion)
                .options(finalOptions)
                .lessonId(finalLessonId)
                .courseId(courseId)
                .pdfEvidence(evidence.toString().trim())
                .rawChunks(chunks)
                .dbExplanation(dbExplanation)
                .correctAnswerText(correctAnswerText)
                .build();
    }

    /**
     * Tự động lưu lời giải thích AI vào MySQL DB nếu câu hỏi chưa có sẵn lời giải thích.
     */
    public boolean saveExplanationIfMissing(Integer questionId, String explanation) {
        if (questionId == null || explanation == null || explanation.isBlank()) {
            return false;
        }
        return sqlTool.updateQuestionExplanation(questionId, explanation);
    }
}
