
package com.example.back_end.service.impl;

import com.example.back_end.dto.response.StudentLessonDetailResponse;

import com.example.back_end.entity.Lesson;
import com.example.back_end.entity.Quiz;
import com.example.back_end.entity.QuizResult;
import com.example.back_end.entity.User;

import com.example.back_end.enumType.CourseStatus;
import com.example.back_end.enumType.QuizStatus;
import com.example.back_end.enumType.ResultStatus;

import com.example.back_end.repository.*;

import com.example.back_end.service.StudentLessonDetailService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class StudentLessonDetailServiceImpl
        implements StudentLessonDetailService {

    private final LessonRepository lessonRepository;

    private final LessonContentRepository
            lessonContentRepository;

    private final QuizRepository
            lessonQuizRepository;

    private final QuizResultRepository
            quizResultRepository;

    private final CourseRegistrationRepository
            courseRegistrationRepository;

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public StudentLessonDetailResponse getLessonDetail(
            Integer courseId,
            Integer lessonId
    ) {

        // ==========================================
        // 1. KIỂM TRA ID
        // ==========================================

        if (courseId == null || courseId <= 0
                || lessonId == null || lessonId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "ID khóa học hoặc bài học không hợp lệ"
            );
        }

        // ==========================================
        // 2. KIỂM TRA ĐĂNG NHẬP
        // ==========================================

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || "anonymousUser".equals(
                authentication.getPrincipal())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Vui lòng đăng nhập"
            );
        }

        // ==========================================
        // 3. LẤY USER
        // ==========================================

        User user = userRepository
                .findByUsername(authentication.getName())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Không tìm thấy học viên"
                        )
                );

        Integer userId = user.getUserId();

        // ==========================================
        // 4. KIỂM TRA HỌC VIÊN ĐÃ MUA
        // ==========================================

        boolean hasPurchased =
                courseRegistrationRepository
                        .hasPurchasedCourse(
                                userId,
                                courseId
                        );

        if (!hasPurchased) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Bạn chưa mua khóa học này"
            );
        }

        // ==========================================
        // 5. LẤY BÀI HỌC TỪ REPOSITORY
        // ==========================================

        Lesson lesson = lessonRepository
                .findLessonForStudent(
                        courseId,
                        lessonId,
                        CourseStatus.Published
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Không tìm thấy bài học "
                                        + "trong khóa học đã xuất bản"
                        )
                );

        // ==========================================
        // 6. LẤY VIDEO, PDF, TEXT
        // ==========================================

        List<StudentLessonDetailResponse.LessonContentItem>
                contents = lessonContentRepository
                .findContentsByLessonId(lessonId)
                .stream()
                .map(content ->
                        StudentLessonDetailResponse
                                .LessonContentItem
                                .builder()
                                .contentId(
                                        content.getContentId()
                                )
                                .title(
                                        content.getTitle()
                                )
                                .contentType(
                                        String.valueOf(
                                                content.getContentType()
                                        )
                                )
                                .contentData(
                                        content.getContentData()
                                )
                                .orderNum(
                                        content.getOrderNum()
                                )
                                .build()
                )
                .toList();

        // ==========================================
        // 7. LẤY QUIZ (CHỈ BÀI ĐÃ PUBLISHED) & KẾT QUẢ ĐÃ NỘP
        // ==========================================

        List<Quiz> lessonQuizEntities = lessonQuizRepository.findQuizzesByLessonId(lessonId);

        var chapter = lesson.getChapter();
        Quiz chapterQuizEntity = chapter != null
                ? lessonQuizRepository
                        .findFirstByChapter_ChapterIdAndLessonIsNullAndStatusOrderByQuizIdAsc(
                                chapter.getChapterId(),
                                QuizStatus.Published
                        )
                        .orElse(null)
                : null;

        List<Integer> quizIds = new ArrayList<>();
        for (Quiz q : lessonQuizEntities) {
            if (q.getQuizId() != null) quizIds.add(q.getQuizId());
        }
        if (chapterQuizEntity != null && chapterQuizEntity.getQuizId() != null) {
            quizIds.add(chapterQuizEntity.getQuizId());
        }

        Map<Integer, QuizResult> resultByQuizId = new HashMap<>();
        if (!quizIds.isEmpty()) {
            List<Integer> distinctQuizIds = quizIds.stream().filter(Objects::nonNull).distinct().toList();
            for (QuizResult qr : quizResultRepository
                    .findByStudent_UserIdAndQuiz_QuizIdInAndSubmittedAtIsNotNullOrderBySubmittedAtDescResultIdDesc(
                            userId,
                            distinctQuizIds
                    )) {
                if (qr.getQuiz() != null && qr.getQuiz().getQuizId() != null) {
                    resultByQuizId.putIfAbsent(qr.getQuiz().getQuizId(), qr);
                }
            }
        }

        List<StudentLessonDetailResponse.LessonQuizItem> quizzes = lessonQuizEntities.stream()
                .map(q -> toLessonQuizItem(q, resultByQuizId))
                .toList();

        StudentLessonDetailResponse.LessonQuizItem chapterQuizItem = chapterQuizEntity != null
                ? toLessonQuizItem(chapterQuizEntity, resultByQuizId)
                : null;

        // ==========================================
        // 8. TRẢ DỮ LIỆU
        // ==========================================

        var course = chapter != null ? chapter.getCourse() : null;

        return StudentLessonDetailResponse.builder()
                .courseId(course != null ? course.getCourseId() : null)
                .courseTitle(course != null ? course.getTitle() : null)

                .chapterId(chapter != null ? chapter.getChapterId() : null)
                .chapterTitle(chapter != null ? chapter.getTitle() : null)

                .lessonId(lesson.getLessonId())
                .lessonTitle(lesson.getTitle())
                .lessonOrder(lesson.getOrderNum())

                .contents(contents)
                .quizzes(quizzes)
                .chapterQuiz(chapterQuizItem)
                .build();
    }

    private StudentLessonDetailResponse.LessonQuizItem toLessonQuizItem(
            Quiz quiz,
            Map<Integer, QuizResult> resultByQuizId
    ) {
        QuizResult existing = quiz.getQuizId() != null ? resultByQuizId.get(quiz.getQuizId()) : null;
        return StudentLessonDetailResponse.LessonQuizItem.builder()
                .quizId(quiz.getQuizId())
                .title(quiz.getTitle())
                .attempted(existing != null)
                .resultId(existing != null ? existing.getResultId() : null)
                .score(existing != null ? existing.getScore() : null)
                .passed(existing != null ? existing.getStatus() == ResultStatus.Pass : null)
                .build();
    }
}
