package com.example.back_end.tools;

import com.example.back_end.entity.Answer;
import com.example.back_end.entity.Chapter;
import com.example.back_end.entity.Course;
import com.example.back_end.entity.Lesson;
import com.example.back_end.entity.LessonContent;
import com.example.back_end.entity.Question;
import com.example.back_end.enumType.ContentType;
import com.example.back_end.enumType.CourseStatus;
import com.example.back_end.enumType.GeneralStatus;
import com.example.back_end.repository.AnswerRepository;
import com.example.back_end.repository.ChapterRepository;
import com.example.back_end.repository.CourseRepository;
import com.example.back_end.repository.LessonContentRepository;
import com.example.back_end.repository.LessonRepository;
import com.example.back_end.repository.QuestionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class SqlTool {

    private final CourseRepository courseRepository;
    private final ChapterRepository chapterRepository;
    private final LessonRepository lessonRepository;
    private final LessonContentRepository lessonContentRepository;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final ObjectMapper objectMapper;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LessonMetadata {
        private Integer lessonId;
        private String lessonTitle;
        private Integer chapterId;
        private String chapterTitle;
        private Integer courseId;
        private String courseTitle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizQuestionMetadata {
        private Integer questionId;
        private Integer quizId;
        private String quizTitle;
        private Integer lessonId;
        private String questionText;
        private String explanation;
        private List<AnswerItem> answers;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnswerItem {
        private Integer answerId;
        private String content;
        private Boolean isCorrect;
    }

    @Transactional(readOnly = true)
    public Optional<LessonMetadata> getLessonMetadata(Integer lessonId) {
        if (lessonId == null) return Optional.empty();
        try {
            return lessonRepository.findById(lessonId).map(lesson -> {
                Chapter chapter = lesson.getChapter();
                Course course = chapter != null ? chapter.getCourse() : null;
                boolean hidden = lesson.getStatus() != GeneralStatus.Active
                        || chapter == null || chapter.getStatus() != GeneralStatus.Active
                        || course == null || course.getStatus() != CourseStatus.Published
                        || (course.getCategory() != null && Boolean.FALSE.equals(course.getCategory().getStatus()));
                if (hidden) {
                    return null;
                }

                String chapterTitle = chapter.getTitle();
                Integer chapterId = chapter.getChapterId();
                Integer courseId = course.getCourseId();
                String courseTitle = course.getTitle();

                return LessonMetadata.builder()
                        .lessonId(lesson.getLessonId())
                        .lessonTitle(lesson.getTitle())
                        .chapterId(chapterId)
                        .chapterTitle(chapterTitle)
                        .courseId(courseId)
                        .courseTitle(courseTitle)
                        .build();
            });
        } catch (Exception e) {
            log.warn("Lỗi truy vấn metadata bài học {}: {}", lessonId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Lấy thông tin tổng quan an toàn về khóa học và lộ trình các chương/bài học đang mở (Active) để AI đọc.
     * Che hoàn toàn mọi mã ID, email, username, mật khẩu, đường dẫn nội bộ và các chương/bài học đang bị ẩn (Inactive).
     */
    @Transactional(readOnly = true)
    public String getSafeCourseOverview(Integer courseId) {
        if (courseId == null) {
            return "Chưa xác định thông tin khóa học.";
        }
        try {
            Optional<Course> optCourse = courseRepository.findById(courseId);
            if (optCourse.isEmpty() || optCourse.get().getStatus() == CourseStatus.Hidden) {
                return "Thông tin khóa học hiện chưa khả dụng.";
            }

            Course course = optCourse.get();
            StringBuilder sb = new StringBuilder();

            if (course.getTitle() != null && !course.getTitle().isBlank()) {
                sb.append("Tên khóa học: ").append(course.getTitle().trim()).append("\n");
            }

            // Chỉ lấy họ tên giảng viên, che hoàn toàn ID, email, username, passwordHash, role
            String instructorName = null;
            if (course.getInstructor() != null && course.getInstructor().getFullName() != null
                    && !course.getInstructor().getFullName().isBlank()) {
                instructorName = course.getInstructor().getFullName().trim();
            }
            sb.append("Giảng viên phụ trách: ")
                    .append(instructorName != null ? instructorName : "Đang cập nhật")
                    .append("\n");

            if (course.getCategory() != null
                    && !Boolean.FALSE.equals(course.getCategory().getStatus())
                    && course.getCategory().getName() != null
                    && !course.getCategory().getName().isBlank()) {
                sb.append("Danh mục: ").append(course.getCategory().getName().trim()).append("\n");
            }

            if (course.getPrice() != null) {
                if (course.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                    sb.append("Học phí: Miễn phí\n");
                } else {
                    NumberFormat vnFormat = NumberFormat.getNumberInstance(Locale.of("vi", "VN"));
                    sb.append("Học phí: ").append(vnFormat.format(course.getPrice())).append(" đồng\n");
                }
            }

            if (course.getDescription() != null && !course.getDescription().isBlank()) {
                String desc = course.getDescription().trim();
                if (desc.length() > 1000) {
                    desc = desc.substring(0, 1000) + "...";
                }
                sb.append("Mô tả khóa học: ").append(desc).append("\n");
            }

            String outcomes = formatLearningOutcomes(course.getLearningOutcomes());
            if (!outcomes.isBlank()) {
                sb.append("Mục tiêu đầu ra khóa học: ").append(outcomes).append("\n");
            }

            // Chỉ liệt kê các chương và bài học đang Active, che toàn bộ chapterId/lessonId và mục Inactive
            List<Chapter> chapters = chapterRepository.findByCourse_CourseIdOrderByOrderNumAscChapterIdAsc(courseId);
            List<Chapter> activeChapters = chapters.stream()
                    .filter(ch -> ch.getStatus() == GeneralStatus.Active)
                    .toList();

            if (!activeChapters.isEmpty()) {
                sb.append("Các chương học công khai của khóa học (tổng cộng ")
                        .append(activeChapters.size())
                        .append(" chương):\n");
                int chIndex = 1;
                for (Chapter ch : activeChapters) {
                    sb.append("Chương ").append(chIndex).append(": ")
                            .append(ch.getTitle() != null ? ch.getTitle().trim() : "Chưa đặt tên");
                    if (ch.getDescription() != null && !ch.getDescription().isBlank()) {
                        String chDesc = ch.getDescription().trim();
                        if (chDesc.length() > 250) {
                            chDesc = chDesc.substring(0, 250) + "...";
                        }
                        sb.append(" (Mô tả: ").append(chDesc).append(")");
                    }

                    List<Lesson> activeLessons = lessonRepository
                            .findByChapter_ChapterIdOrderByOrderNumAscLessonIdAsc(ch.getChapterId())
                            .stream()
                            .filter(l -> l.getStatus() == GeneralStatus.Active)
                            .toList();
                    if (!activeLessons.isEmpty()) {
                        List<String> lessonTitles = activeLessons.stream()
                                .map(l -> l.getTitle() != null ? l.getTitle().trim() : "Bài học")
                                .toList();
                        sb.append(" | Gồm các bài học: ").append(String.join(", ", lessonTitles));
                    }
                    sb.append("\n");
                    chIndex++;
                }
            }

            return sb.toString().trim();
        } catch (Exception e) {
            log.warn("Lỗi lấy thông tin tổng quan an toàn cho khóa học {}: {}", courseId, e.getMessage());
            return "Thông tin khóa học hiện chưa khả dụng.";
        }
    }

    private String formatLearningOutcomes(String rawOutcomes) {
        if (rawOutcomes == null || rawOutcomes.isBlank()) return "";
        String trimmed = rawOutcomes.trim();
        if (trimmed.startsWith("[")) {
            try {
                JsonNode arr = objectMapper.readTree(trimmed);
                if (arr.isArray()) {
                    List<String> items = new ArrayList<>();
                    for (JsonNode n : arr) {
                        String txt = n.asText("").trim();
                        if (!txt.isEmpty()) items.add(txt);
                    }
                    return String.join("; ", items);
                }
            } catch (Exception ignored) {
            }
        }
        return trimmed;
    }

    public List<LessonContent> getLessonPdfFiles(Integer lessonId) {
        if (lessonId == null) return List.of();
        try {
            return lessonContentRepository.findPdfsByLessonId(lessonId);
        } catch (Exception e) {
            log.warn("Lỗi truy vấn file PDF của bài học {}: {}", lessonId, e.getMessage());
            return List.of();
        }
    }

    public List<LessonContent> getAllPdfContents() {
        try {
            List<LessonContent> all = lessonContentRepository.findAll();
            List<LessonContent> pdfs = new ArrayList<>();
            for (LessonContent lc : all) {
                if (isVisibleActivePdf(lc)) {
                    pdfs.add(lc);
                }
            }
            return pdfs;
        } catch (Exception e) {
            log.warn("Lỗi truy vấn tất cả PDF contents: {}", e.getMessage());
            return List.of();
        }
    }

    private boolean isVisibleActivePdf(LessonContent lc) {
        if (lc == null || lc.getContentType() != ContentType.PDF || lc.getStatus() != GeneralStatus.Active) {
            return false;
        }
        Lesson lesson = lc.getLesson();
        Chapter chapter = lesson != null ? lesson.getChapter() : null;
        Course course = chapter != null ? chapter.getCourse() : null;
        boolean categoryHidden = course != null && course.getCategory() != null
                && Boolean.FALSE.equals(course.getCategory().getStatus());
        return lesson != null && lesson.getStatus() == GeneralStatus.Active
                && chapter != null && chapter.getStatus() == GeneralStatus.Active
                && course != null && course.getStatus() == CourseStatus.Published
                && !categoryHidden;
    }

    public Optional<QuizQuestionMetadata> getQuizQuestionContext(Integer questionId) {
        if (questionId == null) return Optional.empty();
        try {
            Optional<Question> optQ = questionRepository.findById(questionId);
            if (optQ.isEmpty()) return Optional.empty();
            Question q = optQ.get();

            List<Answer> answers = answerRepository.findByQuestion_QuestionIdOrderByAnswerIdAsc(questionId);
            List<AnswerItem> answerItems = new ArrayList<>();
            for (Answer a : answers) {
                answerItems.add(AnswerItem.builder()
                        .answerId(a.getAnswerId())
                        .content(a.getContent())
                        .isCorrect(a.getIsCorrect())
                        .build());
            }

            Integer quizId = null;
            String quizTitle = null;
            Integer lessonId = null;
            if (q.getQuiz() != null) {
                quizId = q.getQuiz().getQuizId();
                quizTitle = q.getQuiz().getTitle();
                if (q.getQuiz().getLesson() != null) {
                    lessonId = q.getQuiz().getLesson().getLessonId();
                }
            }

            return Optional.of(QuizQuestionMetadata.builder()
                    .questionId(q.getQuestionId())
                    .quizId(quizId)
                    .quizTitle(quizTitle)
                    .lessonId(lessonId)
                    .questionText(q.getContent())
                    .explanation(q.getExplanation())
                    .answers(answerItems)
                    .build());
        } catch (Exception e) {
            log.warn("Lỗi truy vấn câu hỏi trắc nghiệm {}: {}", questionId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Cập nhật lời giải thích vào MySQL DB nếu câu hỏi chưa có lời giải thích.
     * Giúp hệ thống tái sử dụng câu trả lời của AI cho các học sinh tra cứu sau này mà không tốn thêm token.
     */
    @Transactional
    public boolean updateQuestionExplanation(Integer questionId, String explanation) {
        if (questionId == null || explanation == null || explanation.isBlank()) {
            return false;
        }
        try {
            Optional<Question> optQ = questionRepository.findById(questionId);
            if (optQ.isPresent()) {
                Question q = optQ.get();
                if (q.getExplanation() == null || q.getExplanation().isBlank()) {
                    q.setExplanation(explanation.trim());
                    questionRepository.save(q);
                    log.info("[SqlTool] Đã tự động lưu lời giải thích AI vào MySQL DB cho Question ID: {}", questionId);
                    return true;
                }
            }
        } catch (Exception e) {
            log.warn("[SqlTool] Không thể lưu lời giải thích vào DB cho Question {}: {}", questionId, e.getMessage());
        }
        return false;
    }
}
