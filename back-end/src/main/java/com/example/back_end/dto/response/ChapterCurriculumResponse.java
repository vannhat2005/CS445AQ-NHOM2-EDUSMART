
package com.example.back_end.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChapterCurriculumResponse {

    private Integer chapterId;

    private String title;

    private String description;

    private Integer orderNum;

    private Integer totalLessons;

    private List<LessonCurriculumResponse> lessons;

    private ChapterQuizCurriculumResponse chapterQuiz;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChapterQuizCurriculumResponse {
        private Integer quizId;
        private String title;
        private Integer timeLimit;
        private java.math.BigDecimal passingScore;
        private String status;
        private Boolean attempted;
        private Integer resultId;
        private java.math.BigDecimal score;
        private Boolean passed;
    }
}
