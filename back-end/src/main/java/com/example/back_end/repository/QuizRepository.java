package com.example.back_end.repository;


import com.example.back_end.entity.Quiz;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface QuizRepository
        extends JpaRepository<Quiz, Integer> {

    // Trắc nghiệm thuộc bài học
    @Query("""
        SELECT COUNT(q)
        FROM Quiz q
        WHERE q.lesson.chapter.course.instructor.userId = :id
          AND q.chapter IS NULL
    """)
    long countLessonQuizzes(@Param("id") Integer id);

    // Kiểm tra cuối chương
    @Query("""
        SELECT COUNT(q)
        FROM Quiz q
        WHERE q.chapter.course.instructor.userId = :id
          AND q.lesson IS NULL
    """)
    long countChapterTests(@Param("id") Integer id);


    // Tổng Quiz thường + Quiz cuối chương đang Published trong các chương/bài học Active
    @Query("""
        SELECT COUNT(DISTINCT q.quizId)
        FROM Quiz q
        LEFT JOIN q.lesson l
        LEFT JOIN l.chapter lessonChapter
        LEFT JOIN q.chapter finalChapter
        WHERE q.status = com.example.back_end.enumType.QuizStatus.Published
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
    long countQuizzesByCourseId(
            @Param("courseId") Integer courseId
    );

    @Query("""
        SELECT q
        FROM Quiz q
        WHERE q.lesson.lessonId = :lessonId
          AND q.status = com.example.back_end.enumType.QuizStatus.Published
          AND q.lesson.status = com.example.back_end.enumType.GeneralStatus.Active
          AND q.lesson.chapter.status = com.example.back_end.enumType.GeneralStatus.Active
        ORDER BY q.quizId ASC
    """)
    List<Quiz> findQuizzesByLessonId(
            @Param("lessonId") Integer lessonId
    );

    // Lấy bài kiểm tra cuối chương (không thuộc bài học lẻ)
    java.util.Optional<Quiz> findByChapter_ChapterIdAndLessonIsNull(Integer chapterId);

    // Lấy bài kiểm tra cuối chương theo trạng thái (ví dụ Published cho học sinh)
    java.util.Optional<Quiz> findFirstByChapter_ChapterIdAndLessonIsNullAndStatusOrderByQuizIdAsc(
            Integer chapterId,
            com.example.back_end.enumType.QuizStatus status
    );

    List<Quiz> findByChapter_ChapterIdAndLessonIsNullOrderByQuizIdAsc(Integer chapterId);
}
