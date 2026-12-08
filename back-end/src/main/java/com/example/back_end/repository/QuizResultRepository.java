
package com.example.back_end.repository;

import com.example.back_end.entity.QuizResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface QuizResultRepository
        extends JpaRepository<QuizResult, Integer> {

    boolean existsByQuiz_QuizIdAndStudent_UserIdAndSubmittedAtIsNotNull(
            Integer quizId,
            Integer studentId
    );

    Optional<QuizResult> findFirstByQuiz_QuizIdAndStudent_UserIdAndSubmittedAtIsNotNullOrderBySubmittedAtDescResultIdDesc(
            Integer quizId,
            Integer studentId
    );

    List<QuizResult> findByStudent_UserIdAndQuiz_QuizIdInAndSubmittedAtIsNotNullOrderBySubmittedAtDescResultIdDesc(
            Integer studentId,
            Collection<Integer> quizIds
    );

    // Đếm số Quiz khác nhau mà học viên đã nộp (chỉ tính Quiz Published trong chương/bài học Active)
    // Bao gồm Quiz bài học và Quiz cuối chương
    @Query("""
        SELECT COUNT(DISTINCT q.quizId)
        FROM QuizResult qr
        JOIN qr.quiz q
        LEFT JOIN q.lesson l
        LEFT JOIN l.chapter lessonChapter
        LEFT JOIN q.chapter finalChapter
        WHERE qr.student.userId = :userId
          AND qr.submittedAt IS NOT NULL
          AND q.status = com.example.back_end.enumType.QuizStatus.Published
          AND (
              (lessonChapter IS NOT NULL
                  AND lessonChapter.course.courseId = :courseId
                  AND lessonChapter.status = com.example.back_end.enumType.GeneralStatus.Active
                  AND l.status = com.example.back_end.enumType.GeneralStatus.Active)
              OR (finalChapter IS NOT NULL
                  AND q.lesson IS NULL
                  AND finalChapter.course.courseId = :courseId
                  AND finalChapter.status = com.example.back_end.enumType.GeneralStatus.Active)
          )
    """)
    long countCompletedQuizzes(
            @Param("userId") Integer userId,
            @Param("courseId") Integer courseId
    );
}
