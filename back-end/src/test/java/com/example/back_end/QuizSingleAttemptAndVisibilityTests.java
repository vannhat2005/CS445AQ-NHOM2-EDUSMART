package com.example.back_end;

import com.example.back_end.dto.request.StudentQuizSubmitRequest;
import com.example.back_end.dto.response.CourseCurriculumResponse;
import com.example.back_end.dto.response.StudentLessonDetailResponse;
import com.example.back_end.dto.response.StudentQuizDetailResponse;
import com.example.back_end.dto.response.StudentQuizSubmitResponse;
import com.example.back_end.entity.*;
import com.example.back_end.enumType.*;
import com.example.back_end.mapper.ChapterMapper;
import com.example.back_end.mapper.CourseMapper;
import com.example.back_end.rag.LessonPdfProducer;
import com.example.back_end.rag.PdfLoader;
import com.example.back_end.rag.VectorDb;
import com.example.back_end.repository.*;
import com.example.back_end.service.impl.CourseServiceImpl;
import com.example.back_end.service.impl.StudentLessonDetailServiceImpl;
import com.example.back_end.service.impl.StudentQuizServiceImpl;
import com.example.back_end.tools.LessonTool;
import com.example.back_end.tools.SqlTool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class QuizSingleAttemptAndVisibilityTests {

    private final Map<Integer, User> users = new HashMap<>();
    private final Map<Integer, Course> courses = new HashMap<>();
    private final Map<Integer, Chapter> chapters = new HashMap<>();
    private final Map<Integer, Lesson> lessons = new HashMap<>();
    private final Map<Integer, LessonContent> contents = new HashMap<>();
    private final Map<Integer, Quiz> quizzes = new HashMap<>();
    private final Map<Integer, List<Question>> questionsByQuiz = new HashMap<>();
    private final Map<Integer, List<Answer>> answersByQuiz = new HashMap<>();
    private final List<QuizResult> savedResults = new ArrayList<>();
    private final List<StudentAnswer> savedStudentAnswers = new ArrayList<>();
    private final Set<String> purchasedPairs = new HashSet<>();

    private int resultSeq = 700;
    private int studentAnswerSeq = 1;

    private StudentQuizServiceImpl studentQuizService;
    private StudentLessonDetailServiceImpl studentLessonDetailService;
    private CourseServiceImpl courseService;
    private LessonTool lessonTool;

    private User student;
    private Category visibleCategory;
    private Course publishedCourse;
    private Chapter activeChapter;
    private Lesson activeLesson;

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> iface, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "toString" -> iface.getSimpleName() + "Stub";
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> null;
                        };
                    }
                    return handler.invoke(proxy, method, args);
                }
        );
    }

    @BeforeEach
    void setUp() {
        UserRepository userRepository = stub(UserRepository.class, (proxy, method, args) -> {
            if ("findByUsername".equals(method.getName())) {
                String uname = (String) args[0];
                return users.values().stream().filter(u -> Objects.equals(u.getUsername(), uname)).findFirst();
            }
            return null;
        });

        CourseRegistrationRepository regRepo = stub(CourseRegistrationRepository.class, (proxy, method, args) -> {
            if ("hasPurchasedCourse".equals(method.getName())) {
                return purchasedPairs.contains(args[0] + ":" + args[1]);
            }
            return false;
        });

        QuizRepository quizRepository = stub(QuizRepository.class, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "findById" -> Optional.ofNullable(quizzes.get(args[0]));
                case "findQuizzesByLessonId" -> {
                    Integer lId = (Integer) args[0];
                    yield quizzes.values().stream()
                            .filter(q -> q.getLesson() != null && Objects.equals(q.getLesson().getLessonId(), lId))
                            .filter(q -> q.getStatus() == QuizStatus.Published)
                            .filter(q -> q.getLesson().getStatus() == GeneralStatus.Active)
                            .filter(q -> q.getLesson().getChapter() != null && q.getLesson().getChapter().getStatus() == GeneralStatus.Active)
                            .sorted(Comparator.comparing(Quiz::getQuizId))
                            .toList();
                }
                case "findFirstByChapter_ChapterIdAndLessonIsNullAndStatusOrderByQuizIdAsc" -> {
                    Integer chId = (Integer) args[0];
                    QuizStatus st = (QuizStatus) args[1];
                    yield quizzes.values().stream()
                            .filter(q -> q.getLesson() == null && q.getChapter() != null
                                    && Objects.equals(q.getChapter().getChapterId(), chId)
                                    && q.getStatus() == st)
                            .sorted(Comparator.comparing(Quiz::getQuizId))
                            .findFirst();
                }
                default -> null;
            };
        });

        QuestionRepository questionRepository = stub(QuestionRepository.class, (proxy, method, args) -> {
            if ("findByQuiz_QuizIdOrderByQuestionIdAsc".equals(method.getName())) {
                return questionsByQuiz.getOrDefault(args[0], List.of());
            }
            return List.of();
        });

        AnswerRepository answerRepository = stub(AnswerRepository.class, (proxy, method, args) -> {
            if ("findByQuestion_Quiz_QuizIdOrderByAnswerIdAsc".equals(method.getName())) {
                return answersByQuiz.getOrDefault(args[0], List.of());
            }
            return List.of();
        });

        QuizResultRepository quizResultRepository = stub(QuizResultRepository.class, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "save" -> {
                    QuizResult qr = (QuizResult) args[0];
                    if (qr.getResultId() == null) {
                        qr.setResultId(++resultSeq);
                    }
                    savedResults.add(qr);
                    yield qr;
                }
                case "existsByQuiz_QuizIdAndStudent_UserIdAndSubmittedAtIsNotNull" -> {
                    Integer qId = (Integer) args[0];
                    Integer uId = (Integer) args[1];
                    yield savedResults.stream().anyMatch(r -> r.getQuiz() != null
                            && Objects.equals(r.getQuiz().getQuizId(), qId)
                            && r.getStudent() != null
                            && Objects.equals(r.getStudent().getUserId(), uId)
                            && r.getSubmittedAt() != null);
                }
                case "findFirstByQuiz_QuizIdAndStudent_UserIdAndSubmittedAtIsNotNullOrderBySubmittedAtDescResultIdDesc" -> {
                    Integer qId = (Integer) args[0];
                    Integer uId = (Integer) args[1];
                    yield savedResults.stream()
                            .filter(r -> r.getQuiz() != null
                                    && Objects.equals(r.getQuiz().getQuizId(), qId)
                                    && r.getStudent() != null
                                    && Objects.equals(r.getStudent().getUserId(), uId)
                                    && r.getSubmittedAt() != null)
                            .sorted(Comparator.comparing(QuizResult::getSubmittedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                                    .thenComparing(QuizResult::getResultId, Comparator.nullsLast(Comparator.reverseOrder())))
                            .findFirst();
                }
                case "findByStudent_UserIdAndQuiz_QuizIdInAndSubmittedAtIsNotNullOrderBySubmittedAtDescResultIdDesc" -> {
                    Integer uId = (Integer) args[0];
                    @SuppressWarnings("unchecked")
                    Collection<Integer> qIds = (Collection<Integer>) args[1];
                    yield savedResults.stream()
                            .filter(r -> r.getStudent() != null && Objects.equals(r.getStudent().getUserId(), uId))
                            .filter(r -> r.getQuiz() != null && qIds.contains(r.getQuiz().getQuizId()))
                            .filter(r -> r.getSubmittedAt() != null)
                            .toList();
                }
                default -> null;
            };
        });

        StudentAnswerRepository studentAnswerRepository = stub(StudentAnswerRepository.class, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "save" -> {
                    StudentAnswer sa = (StudentAnswer) args[0];
                    if (sa.getDetailId() == null) {
                        sa.setDetailId(studentAnswerSeq++);
                    }
                    savedStudentAnswers.add(sa);
                    yield sa;
                }
                case "findByResult_ResultId" -> {
                    Integer rId = (Integer) args[0];
                    yield savedStudentAnswers.stream()
                            .filter(sa -> sa.getResult() != null && Objects.equals(sa.getResult().getResultId(), rId))
                            .toList();
                }
                default -> List.of();
            };
        });

        CourseRepository courseRepository = stub(CourseRepository.class, (proxy, method, args) -> {
            if ("findById".equals(method.getName())) {
                return Optional.ofNullable(courses.get(args[0]));
            }
            return null;
        });

        ChapterRepository chapterRepository = stub(ChapterRepository.class, (proxy, method, args) -> {
            if ("findByCourse_CourseIdAndStatusOrderByOrderNumAscChapterIdAsc".equals(method.getName())) {
                Integer cId = (Integer) args[0];
                GeneralStatus st = (GeneralStatus) args[1];
                return chapters.values().stream()
                        .filter(ch -> ch.getCourse() != null && Objects.equals(ch.getCourse().getCourseId(), cId))
                        .filter(ch -> ch.getStatus() == st)
                        .sorted(Comparator.comparing(Chapter::getOrderNum, Comparator.nullsLast(Integer::compareTo))
                                .thenComparing(Chapter::getChapterId))
                        .toList();
            }
            return List.of();
        });

        LessonRepository lessonRepository = stub(LessonRepository.class, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "findByChapter_ChapterIdAndStatusOrderByOrderNumAscLessonIdAsc" -> {
                    Integer chId = (Integer) args[0];
                    GeneralStatus st = (GeneralStatus) args[1];
                    yield lessons.values().stream()
                            .filter(l -> l.getChapter() != null && Objects.equals(l.getChapter().getChapterId(), chId))
                            .filter(l -> l.getStatus() == st)
                            .sorted(Comparator.comparing(Lesson::getOrderNum, Comparator.nullsLast(Integer::compareTo))
                                    .thenComparing(Lesson::getLessonId))
                            .toList();
                }
                case "findLessonForStudent" -> {
                    Integer cId = (Integer) args[0];
                    Integer lId = (Integer) args[1];
                    CourseStatus cs = (CourseStatus) args[2];
                    Lesson l = lessons.get(lId);
                    if (l == null || l.getStatus() != GeneralStatus.Active) yield Optional.empty();
                    Chapter ch = l.getChapter();
                    if (ch == null || ch.getStatus() != GeneralStatus.Active) yield Optional.empty();
                    Course c = ch.getCourse();
                    if (c == null || !Objects.equals(c.getCourseId(), cId) || c.getStatus() != cs) yield Optional.empty();
                    if (c.getCategory() != null && Boolean.FALSE.equals(c.getCategory().getStatus())) yield Optional.empty();
                    yield Optional.of(l);
                }
                default -> null;
            };
        });

        LessonContentRepository lessonContentRepository = stub(LessonContentRepository.class, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "findContentsByLessonId" -> {
                    Integer lId = (Integer) args[0];
                    yield contents.values().stream()
                            .filter(lc -> lc.getLesson() != null && Objects.equals(lc.getLesson().getLessonId(), lId))
                            .filter(lc -> lc.getStatus() == GeneralStatus.Active)
                            .filter(lc -> lc.getLesson().getStatus() == GeneralStatus.Active)
                            .filter(lc -> lc.getLesson().getChapter() != null && lc.getLesson().getChapter().getStatus() == GeneralStatus.Active)
                            .sorted(Comparator.comparing(LessonContent::getOrderNum, Comparator.nullsLast(Integer::compareTo))
                                    .thenComparing(LessonContent::getContentId))
                            .toList();
                }
                case "findPdfsByCourseId" -> {
                    Integer cId = (Integer) args[0];
                    yield contents.values().stream()
                            .filter(lc -> lc.getContentType() == ContentType.PDF && lc.getStatus() == GeneralStatus.Active)
                            .filter(lc -> lc.getLesson() != null && lc.getLesson().getStatus() == GeneralStatus.Active)
                            .filter(lc -> lc.getLesson().getChapter() != null && lc.getLesson().getChapter().getStatus() == GeneralStatus.Active)
                            .filter(lc -> lc.getLesson().getChapter().getCourse() != null
                                    && Objects.equals(lc.getLesson().getChapter().getCourse().getCourseId(), cId)
                                    && lc.getLesson().getChapter().getCourse().getStatus() == CourseStatus.Published)
                            .toList();
                }
                default -> List.of();
            };
        });

        CourseMapper courseMapper = stub(CourseMapper.class, (p, m, a) -> null);
        ChapterMapper chapterMapper = stub(ChapterMapper.class, (p, m, a) -> List.of());
        CategoryRepository categoryRepository = stub(CategoryRepository.class, (p, m, a) -> null);
        ReviewRepository reviewRepository = stub(ReviewRepository.class, (p, m, a) -> null);

        VectorDb vectorDb = new VectorDb(null, null) {
            @Override
            public boolean hasIndexedSourceFile(Integer courseId, String sourceFile) {
                return true;
            }

            @Override
            public List<PdfLoader.ChunkItem> searchRelevantChunks(String query, Integer lessonId, Integer courseId, int topK) {
                return List.of(
                        PdfLoader.ChunkItem.builder()
                                .text("Nội dung tài liệu hợp lệ")
                                .sourceFile("visible.pdf")
                                .pageNumber(1)
                                .score(0.95)
                                .build(),
                        PdfLoader.ChunkItem.builder()
                                .text("Nội dung tài liệu đã bị ẩn")
                                .sourceFile("hidden.pdf")
                                .pageNumber(2)
                                .score(0.99)
                                .build()
                );
            }
        };

        SqlTool sqlTool = new SqlTool(courseRepository, chapterRepository, lessonRepository,
                lessonContentRepository, questionRepository, answerRepository, null) {
            @Override
            public Optional<LessonMetadata> getLessonMetadata(Integer lessonId) {
                return Optional.of(LessonMetadata.builder()
                        .lessonId(1000)
                        .lessonTitle("Bài 1")
                        .chapterId(100)
                        .chapterTitle("Chương 1")
                        .courseId(10)
                        .courseTitle("Spring Boot")
                        .build());
            }

            @Override
            public String getSafeCourseOverview(Integer courseId) {
                return "Overview";
            }
        };

        LessonPdfProducer lessonPdfProducer = new LessonPdfProducer(null, null, null, null, vectorDb);

        studentQuizService = new StudentQuizServiceImpl(
                quizRepository,
                questionRepository,
                answerRepository,
                quizResultRepository,
                studentAnswerRepository,
                userRepository,
                regRepo
        );
        studentLessonDetailService = new StudentLessonDetailServiceImpl(
                lessonRepository,
                lessonContentRepository,
                quizRepository,
                quizResultRepository,
                regRepo,
                userRepository
        );
        courseService = new CourseServiceImpl(
                courseRepository,
                courseMapper,
                chapterMapper,
                regRepo,
                userRepository,
                categoryRepository,
                chapterRepository,
                lessonRepository,
                lessonContentRepository,
                reviewRepository,
                quizRepository,
                quizResultRepository
        );
        lessonTool = new LessonTool(vectorDb, sqlTool, lessonContentRepository, lessonPdfProducer);

        Role studentRole = new Role();
        studentRole.setRoleId(3);
        studentRole.setRoleName("Student");

        student = new User();
        student.setUserId(99);
        student.setUsername("student1@edusmart.vn");
        student.setFullName("Student Test");
        student.setRole(studentRole);
        users.put(student.getUserId(), student);

        visibleCategory = new Category();
        visibleCategory.setCategoryId(1);
        visibleCategory.setName("Lập trình Web");
        visibleCategory.setStatus(true);

        publishedCourse = new Course();
        publishedCourse.setCourseId(10);
        publishedCourse.setTitle("Spring Boot");
        publishedCourse.setStatus(CourseStatus.Published);
        publishedCourse.setCategory(visibleCategory);
        courses.put(10, publishedCourse);

        activeChapter = new Chapter();
        activeChapter.setChapterId(100);
        activeChapter.setCourse(publishedCourse);
        activeChapter.setTitle("Chương 1");
        activeChapter.setOrderNum(1);
        activeChapter.setStatus(GeneralStatus.Active);
        chapters.put(100, activeChapter);

        activeLesson = new Lesson();
        activeLesson.setLessonId(1000);
        activeLesson.setChapter(activeChapter);
        activeLesson.setTitle("Bài 1");
        activeLesson.setOrderNum(1);
        activeLesson.setStatus(GeneralStatus.Active);
        lessons.put(1000, activeLesson);

        purchasedPairs.add("99:10");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(student.getUsername(), "pw", List.of())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Quiz buildLessonQuiz(Integer quizId, QuizStatus status) {
        Quiz q = new Quiz();
        q.setQuizId(quizId);
        q.setTitle("Lesson Quiz " + quizId);
        q.setLesson(activeLesson);
        q.setStatus(status);
        quizzes.put(quizId, q);
        return q;
    }

    private Quiz buildChapterQuiz(Integer quizId, QuizStatus status) {
        Quiz q = new Quiz();
        q.setQuizId(quizId);
        q.setTitle("Chapter Quiz " + quizId);
        q.setChapter(activeChapter);
        q.setTimeLimit(30);
        q.setStatus(status);
        quizzes.put(quizId, q);
        return q;
    }

    private void addSingleQuestionQuizData(Quiz quiz, int qId, int correctAnsId, int wrongAnsId) {
        Question q1 = new Question();
        q1.setQuestionId(qId);
        q1.setQuiz(quiz);
        q1.setContent("Câu hỏi " + qId + "?");
        q1.setExplanation("Giải thích " + qId);
        q1.setStatus(QuizStatus.Published);

        Question draftQ = new Question();
        draftQ.setQuestionId(qId + 100);
        draftQ.setQuiz(quiz);
        draftQ.setContent("Câu nháp?");
        draftQ.setStatus(QuizStatus.Draft);

        questionsByQuiz.put(quiz.getQuizId(), List.of(q1, draftQ));

        Answer a1 = new Answer();
        a1.setAnswerId(correctAnsId);
        a1.setQuestion(q1);
        a1.setContent("Đáp án đúng");
        a1.setIsCorrect(true);

        Answer a2 = new Answer();
        a2.setAnswerId(wrongAnsId);
        a2.setQuestion(q1);
        a2.setContent("Đáp án sai");
        a2.setIsCorrect(false);

        answersByQuiz.put(quiz.getQuizId(), List.of(a1, a2));
    }

    @Test
    void lessonQuizAndChapterQuizEnforceSingleAttemptAndReturnSavedResultOnRevisit() {
        Quiz lessonQuiz = buildLessonQuiz(501, QuizStatus.Published);
        addSingleQuestionQuizData(lessonQuiz, 1, 11, 12);

        StudentQuizSubmitRequest req = new StudentQuizSubmitRequest();
        req.setTimeSpentSeconds(25);
        req.setAnswers(Map.of(1, 11));

        // 1. Nộp lần 1 bài trắc nghiệm bài học -> thành công
        StudentQuizSubmitResponse firstResp = studentQuizService.submitQuiz(501, req);
        assertEquals(1, firstResp.getTotalQuestions());
        assertEquals(1, firstResp.getCorrectCount());
        assertTrue(firstResp.getPassed());

        // 2. Nộp lần 2 -> 409 CONFLICT
        ResponseStatusException conflict = assertThrows(
                ResponseStatusException.class,
                () -> studentQuizService.submitQuiz(501, req)
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());

        // 3. Mở lại đề thi -> alreadySubmitted = true, kèm existingResult & bỏ câu Draft
        StudentQuizDetailResponse detail = studentQuizService.getQuizDetail(501);
        assertTrue(detail.getAlreadySubmitted());
        assertNotNull(detail.getExistingResult());
        assertEquals(firstResp.getResultId(), detail.getExistingResult().getResultId());
        assertEquals(1, detail.getQuestions().size());
        assertEquals(1, detail.getQuestions().get(0).getQuestionId());

        // 4. Kiểm tra bài kiểm tra cuối chương cũng chỉ làm đúng 1 lần
        Quiz chapterQuiz = buildChapterQuiz(601, QuizStatus.Published);
        addSingleQuestionQuizData(chapterQuiz, 21, 211, 212);

        StudentQuizSubmitRequest chReq = new StudentQuizSubmitRequest();
        chReq.setTimeSpentSeconds(120);
        chReq.setAnswers(Map.of(21, 211));

        StudentQuizSubmitResponse chFirst = studentQuizService.submitQuiz(601, chReq);
        assertTrue(chFirst.getIsTimed());
        assertTrue(chFirst.getPassed());

        ResponseStatusException chConflict = assertThrows(
                ResponseStatusException.class,
                () -> studentQuizService.submitQuiz(601, chReq)
        );
        assertEquals(HttpStatus.CONFLICT, chConflict.getStatusCode());

        StudentQuizDetailResponse chDetail = studentQuizService.getQuizDetail(601);
        assertTrue(chDetail.getAlreadySubmitted());
        assertEquals(chFirst.getResultId(), chDetail.getExistingResult().getResultId());
    }

    @Test
    void hiddenAndInactiveEntitiesAreExcludedForStudents() {
        buildLessonQuiz(701, QuizStatus.Draft);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                ResponseStatusException.class,
                () -> studentQuizService.getQuizDetail(701)
        ).getStatusCode());

        activeLesson.setStatus(GeneralStatus.Inactive);
        buildLessonQuiz(702, QuizStatus.Published);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                ResponseStatusException.class,
                () -> studentQuizService.getQuizDetail(702)
        ).getStatusCode());

        activeLesson.setStatus(GeneralStatus.Active);
        activeChapter.setStatus(GeneralStatus.Inactive);
        buildChapterQuiz(703, QuizStatus.Published);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                ResponseStatusException.class,
                () -> studentQuizService.getQuizDetail(703)
        ).getStatusCode());

        activeChapter.setStatus(GeneralStatus.Active);
        publishedCourse.setStatus(CourseStatus.Hidden);
        assertThrows(IllegalArgumentException.class, () -> courseService.getCourseCurriculum(10, student.getUserId()));

        publishedCourse.setStatus(CourseStatus.Published);
        visibleCategory.setStatus(false);
        assertThrows(IllegalArgumentException.class, () -> courseService.getCourseCurriculum(10, student.getUserId()));
    }

    @Test
    void curriculumAndLessonDetailAndAiHideInactiveContentAndExposeAttemptedState() {
        Chapter inactiveChapter = new Chapter();
        inactiveChapter.setChapterId(101);
        inactiveChapter.setCourse(publishedCourse);
        inactiveChapter.setTitle("Chương ẩn");
        inactiveChapter.setOrderNum(2);
        inactiveChapter.setStatus(GeneralStatus.Inactive);
        chapters.put(101, inactiveChapter);

        Lesson inactiveLesson = new Lesson();
        inactiveLesson.setLessonId(1001);
        inactiveLesson.setChapter(activeChapter);
        inactiveLesson.setTitle("Bài ẩn");
        inactiveLesson.setOrderNum(2);
        inactiveLesson.setStatus(GeneralStatus.Inactive);
        lessons.put(1001, inactiveLesson);

        Quiz publishedChapterQuiz = buildChapterQuiz(801, QuizStatus.Published);
        Quiz publishedLessonQuiz = buildLessonQuiz(802, QuizStatus.Published);
        addSingleQuestionQuizData(publishedChapterQuiz, 31, 311, 312);

        QuizResult completedChapterResult = new QuizResult();
        completedChapterResult.setResultId(901);
        completedChapterResult.setQuiz(publishedChapterQuiz);
        completedChapterResult.setStudent(student);
        completedChapterResult.setScore(BigDecimal.valueOf(8.5));
        completedChapterResult.setStatus(ResultStatus.Pass);
        completedChapterResult.setSubmittedAt(LocalDateTime.now());
        savedResults.add(completedChapterResult);

        LessonContent activeVideo = new LessonContent();
        activeVideo.setContentId(1);
        activeVideo.setLesson(activeLesson);
        activeVideo.setTitle("Video Active");
        activeVideo.setContentType(ContentType.Video);
        activeVideo.setContentData("/api/videos/stream/v1.mp4");
        activeVideo.setOrderNum(1);
        activeVideo.setStatus(GeneralStatus.Active);
        contents.put(1, activeVideo);

        LessonContent hiddenPdf = new LessonContent();
        hiddenPdf.setContentId(2);
        hiddenPdf.setLesson(activeLesson);
        hiddenPdf.setTitle("PDF Bị Ẩn");
        hiddenPdf.setContentType(ContentType.PDF);
        hiddenPdf.setContentData("/api/lesson-content/files/hidden.pdf");
        hiddenPdf.setOrderNum(2);
        hiddenPdf.setStatus(GeneralStatus.Inactive);
        contents.put(2, hiddenPdf);

        LessonContent activePdf = new LessonContent();
        activePdf.setContentId(3);
        activePdf.setLesson(activeLesson);
        activePdf.setTitle("PDF Active");
        activePdf.setContentType(ContentType.PDF);
        activePdf.setContentData("/api/lesson-content/files/visible.pdf");
        activePdf.setOrderNum(3);
        activePdf.setStatus(GeneralStatus.Active);
        contents.put(3, activePdf);

        CourseCurriculumResponse curriculum = courseService.getCourseCurriculum(10, student.getUserId());
        assertEquals(1, curriculum.getChapters().size());
        assertEquals(1, curriculum.getChapters().get(0).getLessons().size());
        assertNotNull(curriculum.getChapters().get(0).getChapterQuiz());
        assertTrue(curriculum.getChapters().get(0).getChapterQuiz().getAttempted());
        assertEquals(8.5, curriculum.getChapters().get(0).getChapterQuiz().getScore().doubleValue());

        StudentLessonDetailResponse lessonDetail = studentLessonDetailService.getLessonDetail(10, 1000);
        assertEquals(2, lessonDetail.getContents().size()); // Chỉ Video Active & PDF Active
        assertEquals(1, lessonDetail.getQuizzes().size());
        assertFalse(lessonDetail.getQuizzes().get(0).getAttempted());
        assertNotNull(lessonDetail.getChapterQuiz());
        assertTrue(lessonDetail.getChapterQuiz().getAttempted());

        LessonTool.KnowledgeResult aiKnowledge = lessonTool.retrieveLessonKnowledge("hỏi gì đó", 1000, 10, 5);
        assertEquals(1, aiKnowledge.getChunksCount());
        assertTrue(aiKnowledge.getContext().contains("Nội dung tài liệu hợp lệ"));
        assertFalse(aiKnowledge.getContext().contains("Nội dung tài liệu đã bị ẩn"));
    }
}
