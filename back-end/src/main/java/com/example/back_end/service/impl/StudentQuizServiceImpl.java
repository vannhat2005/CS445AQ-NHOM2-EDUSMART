package com.example.back_end.service.impl;

import com.example.back_end.dto.request.StudentQuizSubmitRequest;
import com.example.back_end.dto.response.StudentQuizDetailResponse;
import com.example.back_end.dto.response.StudentQuizSubmitResponse;
import com.example.back_end.entity.*;
import com.example.back_end.enumType.CourseStatus;
import com.example.back_end.enumType.GeneralStatus;
import com.example.back_end.enumType.QuizStatus;
import com.example.back_end.enumType.ResultStatus;
import com.example.back_end.repository.*;
import com.example.back_end.service.StudentQuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class StudentQuizServiceImpl implements StudentQuizService {

    private static final BigDecimal PASSING_PERCENTAGE = BigDecimal.valueOf(70.0);
    private static final int PASS_PERCENTAGE_INT = 70;
    private static final int DEFAULT_TIMED_MINUTES = 45;

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final QuizResultRepository quizResultRepository;
    private final StudentAnswerRepository studentAnswerRepository;
    private final UserRepository userRepository;
    private final CourseRegistrationRepository courseRegistrationRepository;

    @Override
    @Transactional(readOnly = true)
    public StudentQuizDetailResponse getQuizDetail(Integer quizId) {
        QuizAccessContext ctx = loadAndValidateQuiz(quizId);
        List<Question> questions = loadPublishedQuestions(ctx.quiz.getQuizId());

        Map<Integer, List<Answer>> answersByQuestion = groupAnswersByQuestion(ctx.quiz.getQuizId());
        List<StudentQuizDetailResponse.QuestionItem> questionItems = buildQuestionItems(questions, answersByQuestion);

        Optional<QuizResult> existingResultOpt = quizResultRepository
                .findFirstByQuiz_QuizIdAndStudent_UserIdAndSubmittedAtIsNotNullOrderBySubmittedAtDescResultIdDesc(
                        quizId,
                        ctx.user.getUserId()
                );

        boolean alreadySubmitted = existingResultOpt.isPresent();
        StudentQuizSubmitResponse existingResult = existingResultOpt
                .map(saved -> buildSavedSubmitResponse(ctx, questions, answersByQuestion, saved, null))
                .orElse(null);

        return StudentQuizDetailResponse.builder()
                .quizId(ctx.quiz.getQuizId())
                .title(ctx.quizTitle)
                .courseId(ctx.courseId)
                .courseTitle(ctx.courseTitle)
                .chapterId(ctx.chapterId)
                .chapterTitle(ctx.chapterTitle)
                .lessonId(ctx.lessonId)
                .lessonTitle(ctx.lessonTitle)
                .isTimed(ctx.isTimed)
                .timeLimit(ctx.effectiveTimeLimit)
                .totalQuestions(questionItems.size())
                .passPercentage(PASS_PERCENTAGE_INT)
                .alreadySubmitted(alreadySubmitted)
                .existingResult(existingResult)
                .questions(questionItems)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public StudentQuizSubmitResponse getQuizResult(Integer quizId) {
        QuizAccessContext ctx = loadAndValidateQuiz(quizId);
        QuizResult saved = quizResultRepository
                .findFirstByQuiz_QuizIdAndStudent_UserIdAndSubmittedAtIsNotNullOrderBySubmittedAtDescResultIdDesc(
                        quizId,
                        ctx.user.getUserId()
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Bạn chưa hoàn thành bài kiểm tra này"
                ));

        List<Question> questions = loadPublishedQuestions(ctx.quiz.getQuizId());
        Map<Integer, List<Answer>> answersByQuestion = groupAnswersByQuestion(ctx.quiz.getQuizId());
        return buildSavedSubmitResponse(ctx, questions, answersByQuestion, saved, null);
    }

    @Override
    @Transactional
    public StudentQuizSubmitResponse submitQuiz(Integer quizId, StudentQuizSubmitRequest request) {
        QuizAccessContext ctx = loadAndValidateQuiz(quizId);

        // Ngăn nộp lại bài kiểm tra: mỗi bài chỉ được làm đúng 1 lần
        if (quizResultRepository.existsByQuiz_QuizIdAndStudent_UserIdAndSubmittedAtIsNotNull(
                quizId,
                ctx.user.getUserId()
        )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Bạn đã hoàn thành bài kiểm tra này. Mỗi bài kiểm tra chỉ được làm 1 lần."
            );
        }

        List<Question> questions = loadPublishedQuestions(quizId);
        if (questions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bài kiểm tra chưa có câu hỏi để chấm");
        }

        Map<Integer, Integer> studentSelections = extractSelections(request);
        Map<Integer, List<Answer>> answersByQuestion = groupAnswersByQuestion(quizId);

        int totalQuestions = questions.size();
        int correctCount = 0;
        int unansweredCount = 0;

        for (Question q : questions) {
            Integer selectedAnswerId = studentSelections.get(q.getQuestionId());
            List<Answer> qAnswers = answersByQuestion.getOrDefault(q.getQuestionId(), Collections.emptyList());
            Integer correctAnswerId = findCorrectAnswerId(qAnswers);

            if (selectedAnswerId == null) {
                unansweredCount++;
            } else if (correctAnswerId != null && correctAnswerId.equals(selectedAnswerId)) {
                correctCount++;
            }
        }

        BigDecimal score = BigDecimal.valueOf(correctCount)
                .multiply(BigDecimal.valueOf(10.0))
                .divide(BigDecimal.valueOf(totalQuestions), 2, RoundingMode.HALF_UP);

        BigDecimal percentage = BigDecimal.valueOf(correctCount)
                .multiply(BigDecimal.valueOf(100.0))
                .divide(BigDecimal.valueOf(totalQuestions), 1, RoundingMode.HALF_UP);

        boolean passed = percentage.compareTo(PASSING_PERCENTAGE) >= 0;

        QuizResult result = new QuizResult();
        result.setQuiz(ctx.quiz);
        result.setStudent(ctx.user);
        result.setScore(score);
        result.setStatus(passed ? ResultStatus.Pass : ResultStatus.Fail);
        result.setAttemptNumber(1);
        result.setSubmittedAt(LocalDateTime.now());
        result = quizResultRepository.save(result);

        for (Question q : questions) {
            Integer selectedAnswerId = studentSelections.get(q.getQuestionId());
            List<Answer> qAnswers = answersByQuestion.getOrDefault(q.getQuestionId(), Collections.emptyList());
            Answer selectedAnswer = findAnswerInQuestion(qAnswers, selectedAnswerId);

            StudentAnswer studentAnswer = new StudentAnswer();
            studentAnswer.setResult(result);
            studentAnswer.setQuestion(q);
            studentAnswer.setSelectedAnswer(selectedAnswer);
            studentAnswer.setIsCorrect(selectedAnswer != null && Boolean.TRUE.equals(selectedAnswer.getIsCorrect()));
            studentAnswerRepository.save(studentAnswer);
        }

        Integer timeSpent = request != null ? request.getTimeSpentSeconds() : null;
        return buildSubmitResponseFromSelections(
                ctx,
                questions,
                answersByQuestion,
                studentSelections,
                result,
                score,
                percentage,
                passed,
                correctCount,
                unansweredCount,
                timeSpent
        );
    }

    private QuizAccessContext loadAndValidateQuiz(Integer quizId) {
        if (quizId == null || quizId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ID bài kiểm tra không hợp lệ");
        }

        User user = getCurrentAuthenticatedUser();
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bài kiểm tra"));

        if (quiz.getStatus() != QuizStatus.Published) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bài kiểm tra chưa được xuất bản hoặc đã bị ẩn");
        }

        Integer courseId = null;
        String courseTitle = null;
        Integer chapterId = null;
        String chapterTitle = null;
        Integer lessonId = null;
        String lessonTitle = null;
        Course course = null;

        if (quiz.getLesson() != null) {
            Lesson l = quiz.getLesson();
            if (l.getStatus() != GeneralStatus.Active) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bài học đã bị ẩn hoặc không khả dụng");
            }
            lessonId = l.getLessonId();
            lessonTitle = l.getTitle();

            Chapter ch = l.getChapter();
            if (ch == null || ch.getStatus() != GeneralStatus.Active) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chương học đã bị ẩn hoặc không khả dụng");
            }
            chapterId = ch.getChapterId();
            chapterTitle = ch.getTitle();
            course = ch.getCourse();
        } else if (quiz.getChapter() != null) {
            Chapter ch = quiz.getChapter();
            if (ch.getStatus() != GeneralStatus.Active) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chương học đã bị ẩn hoặc không khả dụng");
            }
            chapterId = ch.getChapterId();
            chapterTitle = ch.getTitle();
            course = ch.getCourse();
        }

        if (course != null) {
            boolean categoryHidden = course.getCategory() != null
                    && Boolean.FALSE.equals(course.getCategory().getStatus());
            if (course.getStatus() != CourseStatus.Published || categoryHidden) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Khóa học đã bị ẩn hoặc chưa được xuất bản");
            }

            courseId = course.getCourseId();
            courseTitle = course.getTitle();

            boolean isAdmin = user.getRole() != null && "ADMIN".equalsIgnoreCase(user.getRole().getRoleName());
            boolean isInstructor = course.getInstructor() != null
                    && course.getInstructor().getUserId().equals(user.getUserId());
            if (!isAdmin && !isInstructor
                    && !courseRegistrationRepository.hasPurchasedCourse(user.getUserId(), courseId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn chưa đăng ký khóa học này");
            }
        }

        boolean isTimed = (lessonId == null);
        if (quiz.getTimeLimit() != null && quiz.getTimeLimit() <= 0) {
            isTimed = false;
        }
        Integer effectiveTimeLimit = isTimed
                ? (quiz.getTimeLimit() != null && quiz.getTimeLimit() > 0 ? quiz.getTimeLimit() : DEFAULT_TIMED_MINUTES)
                : null;

        String quizTitle = quiz.getTitle() != null && !quiz.getTitle().isBlank()
                ? quiz.getTitle()
                : (lessonId == null ? "Bài kiểm tra cuối chương" : "Bài kiểm tra trắc nghiệm");

        return new QuizAccessContext(
                user, quiz, quizTitle,
                courseId, courseTitle,
                chapterId, chapterTitle,
                lessonId, lessonTitle,
                isTimed, effectiveTimeLimit
        );
    }

    private List<Question> loadPublishedQuestions(Integer quizId) {
        return questionRepository.findByQuiz_QuizIdOrderByQuestionIdAsc(quizId)
                .stream()
                .filter(q -> q.getStatus() != QuizStatus.Draft)
                .toList();
    }

    private Map<Integer, List<Answer>> groupAnswersByQuestion(Integer quizId) {
        List<Answer> allAnswers = answerRepository.findByQuestion_Quiz_QuizIdOrderByAnswerIdAsc(quizId);
        Map<Integer, List<Answer>> answersByQuestion = new HashMap<>();
        for (Answer a : allAnswers) {
            if (a.getQuestion() != null) {
                answersByQuestion.computeIfAbsent(a.getQuestion().getQuestionId(), k -> new ArrayList<>()).add(a);
            }
        }
        return answersByQuestion;
    }

    private List<StudentQuizDetailResponse.QuestionItem> buildQuestionItems(
            List<Question> questions,
            Map<Integer, List<Answer>> answersByQuestion
    ) {
        List<StudentQuizDetailResponse.QuestionItem> questionItems = new ArrayList<>();
        String[] labels = {"A", "B", "C", "D", "E", "F"};
        int questionNumber = 1;

        for (Question q : questions) {
            List<Answer> answers = answersByQuestion.getOrDefault(q.getQuestionId(), Collections.emptyList());
            List<StudentQuizDetailResponse.OptionItem> optionItems = new ArrayList<>();

            for (int i = 0; i < answers.size(); i++) {
                Answer a = answers.get(i);
                String label = i < labels.length ? labels[i] : String.valueOf((char) ('A' + i));
                String rawContent = a.getContent() != null ? a.getContent() : "";
                String title = rawContent;
                String desc = "";

                if (rawContent.contains("||")) {
                    String[] parts = rawContent.split("\\|\\|", 2);
                    title = parts[0].trim();
                    desc = parts.length > 1 ? parts[1].trim() : "";
                }

                optionItems.add(StudentQuizDetailResponse.OptionItem.builder()
                        .answerId(a.getAnswerId())
                        .label(label)
                        .title(title)
                        .description(desc)
                        .build());
            }

            String content = q.getContent();
            String codeSnippet = null;
            String codeLanguage = "YAML";

            if (content != null && content.contains("```")) {
                int firstIdx = content.indexOf("```");
                int secondIdx = content.indexOf("```", firstIdx + 3);
                if (secondIdx > firstIdx) {
                    String fullBlock = content.substring(firstIdx + 3, secondIdx);
                    content = (content.substring(0, firstIdx) + content.substring(secondIdx + 3)).trim();

                    int nl = fullBlock.indexOf('\n');
                    if (nl > 0) {
                        codeLanguage = fullBlock.substring(0, nl).trim();
                        codeSnippet = fullBlock.substring(nl + 1).trim();
                    } else {
                        codeSnippet = fullBlock.trim();
                    }
                }
            }

            questionItems.add(StudentQuizDetailResponse.QuestionItem.builder()
                    .questionId(q.getQuestionId())
                    .questionNumber(questionNumber++)
                    .content(content)
                    .codeSnippet(codeSnippet)
                    .codeLanguage(codeLanguage)
                    .points(BigDecimal.valueOf(1.0))
                    .explanation(q.getExplanation())
                    .options(optionItems)
                    .build());
        }

        return questionItems;
    }

    private Map<Integer, Integer> extractSelections(StudentQuizSubmitRequest request) {
        Map<Integer, Integer> studentSelections = new HashMap<>();
        if (request != null && request.getAnswers() != null) {
            studentSelections.putAll(request.getAnswers());
        }
        if (request != null && request.getSelectedAnswers() != null) {
            for (var item : request.getSelectedAnswers()) {
                if (item.getQuestionId() != null) {
                    studentSelections.put(item.getQuestionId(), item.getAnswerId());
                }
            }
        }
        return studentSelections;
    }

    private StudentQuizSubmitResponse buildSavedSubmitResponse(
            QuizAccessContext ctx,
            List<Question> questions,
            Map<Integer, List<Answer>> answersByQuestion,
            QuizResult saved,
            Integer timeSpentSeconds
    ) {
        List<StudentAnswer> savedAnswers = studentAnswerRepository.findByResult_ResultId(saved.getResultId());
        Map<Integer, Integer> selections = new HashMap<>();
        for (StudentAnswer sa : savedAnswers) {
            if (sa.getQuestion() != null && sa.getSelectedAnswer() != null) {
                selections.put(sa.getQuestion().getQuestionId(), sa.getSelectedAnswer().getAnswerId());
            }
        }

        int totalQuestions = questions.size();
        int correctCount = 0;
        int unansweredCount = 0;

        for (Question q : questions) {
            Integer selectedAnswerId = selections.get(q.getQuestionId());
            Integer correctAnswerId = findCorrectAnswerId(answersByQuestion.getOrDefault(q.getQuestionId(), Collections.emptyList()));
            if (selectedAnswerId == null) {
                unansweredCount++;
            } else if (correctAnswerId != null && correctAnswerId.equals(selectedAnswerId)) {
                correctCount++;
            }
        }

        BigDecimal score = saved.getScore() != null
                ? saved.getScore()
                : (totalQuestions > 0
                ? BigDecimal.valueOf(correctCount).multiply(BigDecimal.valueOf(10.0)).divide(BigDecimal.valueOf(totalQuestions), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO);

        BigDecimal percentage = totalQuestions > 0
                ? BigDecimal.valueOf(correctCount).multiply(BigDecimal.valueOf(100.0)).divide(BigDecimal.valueOf(totalQuestions), 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        boolean passed = saved.getStatus() != null
                ? saved.getStatus() == ResultStatus.Pass
                : percentage.compareTo(PASSING_PERCENTAGE) >= 0;

        return buildSubmitResponseFromSelections(
                ctx,
                questions,
                answersByQuestion,
                selections,
                saved,
                score,
                percentage,
                passed,
                correctCount,
                unansweredCount,
                timeSpentSeconds
        );
    }

    private StudentQuizSubmitResponse buildSubmitResponseFromSelections(
            QuizAccessContext ctx,
            List<Question> questions,
            Map<Integer, List<Answer>> answersByQuestion,
            Map<Integer, Integer> selections,
            QuizResult result,
            BigDecimal score,
            BigDecimal percentage,
            boolean passed,
            int correctCount,
            int unansweredCount,
            Integer timeSpentSeconds
    ) {
        int totalQuestions = questions.size();
        int incorrectCount = Math.max(0, totalQuestions - correctCount - unansweredCount);

        List<StudentQuizSubmitResponse.QuestionFeedback> feedbacks = new ArrayList<>();
        for (Question q : questions) {
            Integer selectedAnswerId = selections.get(q.getQuestionId());
            List<Answer> qAnswers = answersByQuestion.getOrDefault(q.getQuestionId(), Collections.emptyList());
            Integer correctAnswerId = findCorrectAnswerId(qAnswers);
            boolean isCorrect = selectedAnswerId != null && correctAnswerId != null && correctAnswerId.equals(selectedAnswerId);

            feedbacks.add(StudentQuizSubmitResponse.QuestionFeedback.builder()
                    .questionId(q.getQuestionId())
                    .selectedAnswerId(selectedAnswerId)
                    .correctAnswerId(correctAnswerId)
                    .isCorrect(isCorrect)
                    .explanation(q.getExplanation())
                    .build());
        }

        String message = passed
                ? "Chúc mừng bạn đã hoàn thành bài kiểm tra với kết quả ĐẠT!"
                : "Bạn chưa đạt điểm tối thiểu 70%. Hãy ôn tập kỹ nội dung bài học nhé!";

        return StudentQuizSubmitResponse.builder()
                .resultId(result.getResultId())
                .quizId(ctx.quiz.getQuizId())
                .quizTitle(ctx.quizTitle)
                .courseId(ctx.courseId)
                .courseTitle(ctx.courseTitle)
                .chapterId(ctx.chapterId)
                .chapterTitle(ctx.chapterTitle)
                .lessonId(ctx.lessonId)
                .lessonTitle(ctx.lessonTitle)
                .isTimed(ctx.isTimed)
                .timeLimit(ctx.effectiveTimeLimit)
                .timeSpentSeconds(timeSpentSeconds)
                .score(score)
                .totalQuestions(totalQuestions)
                .correctCount(correctCount)
                .incorrectCount(incorrectCount)
                .unansweredCount(unansweredCount)
                .passed(passed)
                .percentage(percentage)
                .message(message)
                .submittedAt(result.getSubmittedAt())
                .feedback(feedbacks)
                .build();
    }

    private Integer findCorrectAnswerId(List<Answer> answers) {
        for (Answer a : answers) {
            if (Boolean.TRUE.equals(a.getIsCorrect())) {
                return a.getAnswerId();
            }
        }
        return null;
    }

    private Answer findAnswerInQuestion(List<Answer> qAnswers, Integer selectedAnswerId) {
        if (selectedAnswerId == null) {
            return null;
        }
        for (Answer a : qAnswers) {
            if (selectedAnswerId.equals(a.getAnswerId())) {
                return a;
            }
        }
        return null;
    }

    private User getCurrentAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập");
        }
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Không tìm thấy học viên"));
    }

    private record QuizAccessContext(
            User user,
            Quiz quiz,
            String quizTitle,
            Integer courseId,
            String courseTitle,
            Integer chapterId,
            String chapterTitle,
            Integer lessonId,
            String lessonTitle,
            boolean isTimed,
            Integer effectiveTimeLimit
    ) {}
}
