package com.example.back_end.agents;

import com.example.back_end.config.AIProperties;
import com.example.back_end.rag.PdfLoader;
import com.example.back_end.rag.VectorDb;
import com.example.back_end.tools.LessonTool;
import com.example.back_end.tools.QuizTool;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class EduAgent {

    private final AIProperties aiProperties;
    private final LessonTool lessonTool;
    private final QuizTool quizTool;
    private final ObjectMapper objectMapper;

    // Khởi tạo HTTP Client để kết nối với Gemini API
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .build();

    // ==================== 1. HỎI ĐÁP NỘI DUNG BÀI HỌC ====================

    public QueryModels.ChatResponse chatLesson(QueryModels.ChatLessonRequest request) {
        String userMsg = request.getMessage() != null ? request.getMessage().trim() : "";

        // Nhận diện câu chào hỏi hoặc giao tiếp thông thường
        if (isConversationalOrSystemQuery(userMsg)) {
            String quickReply = handleConversationalQuery(userMsg);
            return QueryModels.ChatResponse.builder()
                    .success(true)
                    .reply(quickReply)
                    .citations(new ArrayList<>())
                    .lessonId(request.getLessonId())
                    .reasoning("Phản hồi tự nhiên cho giao tiếp người dùng.")
                    .build();
        }

        // Truy xuất nội dung liên quan từ tài liệu PDF bài học
        int topK = aiProperties.getRag().getTopK();
        LessonTool.KnowledgeResult knowledge = lessonTool.retrieveLessonKnowledge(
                userMsg,
                request.getLessonId(),
                request.getCourseId(),
                topK
        );

        // Lấy thông tin bài học và khóa học (che hoàn toàn ID)
        String pdfContext = knowledge.getContext();
        String courseOverview = knowledge.getCourseOverview() != null
                ? knowledge.getCourseOverview()
                : "Chưa có thông tin chi tiết khóa học.";
        String lessonTitle = knowledge.getLessonTitle() != null
                ? knowledge.getLessonTitle()
                : "Bài học hiện tại";
        String chapterTitle = knowledge.getChapterTitle() != null
                ? knowledge.getChapterTitle()
                : "Chương học hiện tại";
        String courseTitle = knowledge.getCourseTitle() != null
                ? knowledge.getCourseTitle()
                : "Khóa học trực tuyến";

        // Tạo System Prompt kết hợp thông tin khóa học an toàn, chương học, bài học và tài liệu PDF
        String systemInstruction = String.format(
                Prompts.LESSON_QA_SYSTEM_PROMPT,
                courseTitle,
                chapterTitle,
                lessonTitle,
                courseOverview,
                pdfContext
        );

        // Gọi Gemini để sinh câu trả lời (kèm thông tin lỗi chi tiết nếu model gặp sự cố)
        GenerationResult genResult = generateContentDetailed(systemInstruction, userMsg);
        boolean aiGenerated = genResult.success();
        String reply;

        if (aiGenerated) {
            reply = cleanMarkdownSymbols(genResult.content());
        } else {
            reply = fallbackLessonReasoning(genResult.errorMessage(), pdfContext);
        }

        // Trả kết quả về Frontend (không đính kèm thẻ Căn cứ PDF Trang... trong chat bài học)
        return QueryModels.ChatResponse.builder()
                .success(true)
                .aiGenerated(aiGenerated)
                .reply(reply)
                .citations(new ArrayList<>())
                .lessonId(request.getLessonId())
                .errorCode(genResult.errorCode())
                .errorMessage(genResult.errorMessage())
                .reasoning(aiGenerated
                        ? "Đã phân tích và trả lời dựa trên thông tin khóa học và tài liệu PDF (" + genResult.modelUsed() + ")."
                        : "Lỗi mô hình AI: " + genResult.errorMessage())
                .build();
    }

    // ==================== 2. NHẬN DIỆN CÂU GIAO TIẾP ====================

    private boolean isConversationalOrSystemQuery(String query) {
        if (query == null || query.isBlank()) return true;

        String lower = query.toLowerCase().trim();

        return lower.contains("het token")
                || lower.contains("hết token")
                || lower.contains("đừng nhắn")
                || lower.contains("dung nhan")
                || lower.contains("có token rồi")
                || lower.contains("co token roi")
                || lower.equals("chào")
                || lower.equals("chào bạn")
                || lower.equals("hello")
                || lower.equals("hi")
                || lower.equals("cảm ơn")
                || lower.equals("cam on")
                || lower.equals("thanks")
                || lower.equals("thank you");
    }

    // ==================== 3. XỬ LÝ CÂU GIAO TIẾP ====================

    private String handleConversationalQuery(String query) {
        String lower = query == null ? "" : query.toLowerCase().trim();

        if (lower.contains("có token rồi") || lower.contains("co token roi")) {
            return "Tôi đã sẵn sàng hỗ trợ bạn. Bạn hãy gửi câu hỏi về nội dung bài học nhé!";
        }

        if (lower.contains("token") || lower.contains("đừng nhắn") || lower.contains("dung nhan")) {
            return "Tôi đã nhận được thông tin. Bạn có thể tiếp tục đặt câu hỏi khi sẵn sàng.";
        }

        if (lower.equals("chào") || lower.equals("chào bạn")
                || lower.equals("hello") || lower.equals("hi")) {
            return "Xin chào bạn! Tôi là Trợ giảng AI EduSmart của bài học này. Bạn cần tôi hỗ trợ giải đáp thắc mắc hay phân tích nội dung nào trong bài học không?";
        }

        if (lower.equals("cảm ơn") || lower.equals("cam on")
                || lower.equals("thanks") || lower.equals("thank you")) {
            return "Không có gì! Rất vui được đồng hành cùng bạn. Chúc bạn học tập thật hiệu quả!";
        }

        return "Tôi luôn sẵn sàng hỗ trợ bạn khi bạn có câu hỏi về bài học.";
    }

    // ==================== 4. NHẬN DIỆN CÂU HỎI TRẮC NGHIỆM ====================

    private boolean isDefaultQuizQuery(String query) {
        if (query == null || query.isBlank()) return true;

        String lower = query.toLowerCase().trim();

        return lower.contains("giải thích ngắn gọn 2-3 câu vì sao đáp án đúng")
                || lower.equals("giải thích")
                || lower.equals("giai thich")
                || lower.equals("tại sao đúng")
                || lower.equals("tai sao dung")
                || lower.equals("vì sao đúng")
                || lower.equals("vi sao dung")
                || lower.equals("tại sao")
                || lower.equals("vì sao")
                || lower.equals("xem giải thích")
                || lower.equals("xem giai thich")
                || lower.equals("xem đáp án")
                || lower.equals("xem dap an");
    }

    // ==================== 5. AI GIẢI THÍCH TRẮC NGHIỆM ====================

    public QueryModels.ChatResponse explainQuiz(QueryModels.ChatQuizRequest request) {

        // Truy xuất ngữ cảnh câu hỏi và tài liệu liên quan
        int topK = aiProperties.getRag().getTopK();
        QuizTool.QuizContextResult qCtx = quizTool.prepareQuizContext(
                request.getQuestionText(),
                request.getOptions(),
                request.getLessonId(),
                request.getCourseId(),
                request.getQuestionId(),
                topK
        );

        // Lấy nội dung tài liệu PDF liên quan
        String pdfEvidence = qCtx.getPdfEvidence();
        List<QueryModels.CitationItem> citations = new ArrayList<>();

        // Lấy danh sách nguồn tài liệu tham khảo
        if (qCtx.getRawChunks() != null) {
            for (var c : qCtx.getRawChunks()) {
                if (VectorDb.isGarbageChunk(c.getText())) continue;

                citations.add(QueryModels.CitationItem.builder()
                        .source(c.getSourceFile() != null
                                ? c.getSourceFile() : "Tài liệu bài học")
                        .page(c.getPageNumber() != null ? c.getPageNumber() : 1)
                        .score(c.getScore() != null ? c.getScore() : 0.0)
                        .build());
            }
        }

        // Chuyển danh sách đáp án sang dạng văn bản A, B, C, D
        StringBuilder optionsStr = new StringBuilder();

        if (qCtx.getOptions() != null) {
            for (int i = 0; i < qCtx.getOptions().size(); i++) {
                char prefix = (char) ('A' + i);
                optionsStr.append(prefix)
                        .append(". ")
                        .append(qCtx.getOptions().get(i))
                        .append("\n");
            }
        }

        // Lấy đáp án học viên lựa chọn và đáp án đúng
        String studentChoice = request.getSelectedOption() != null
                ? request.getSelectedOption()
                : "Học sinh chưa chọn (yêu cầu phân tích)";

        String correctAnswer = qCtx.getCorrectAnswerText() != null
                ? qCtx.getCorrectAnswerText()
                : "Chưa xác định";

        // Ưu tiên sử dụng lời giải thích có sẵn trong MySQL
        if (qCtx.getDbExplanation() != null
                && !qCtx.getDbExplanation().isBlank()
                && qCtx.getDbExplanation().length() > 30) {

            log.info("Lấy lời giải thích có sẵn cho câu hỏi [{}], không tốn token AI.",
                    request.getQuestionId());

            return QueryModels.ChatResponse.builder()
                    .success(true)
                    .reply(qCtx.getDbExplanation())
                    .citations(citations)
                    .lessonId(qCtx.getLessonId())
                    .reasoning("Lời giải thích được lấy trực tiếp từ cơ sở dữ liệu hệ thống.")
                    .build();
        }

        // Lấy lời giải thích của giảng viên nếu có
        String teacherExplanation = qCtx.getDbExplanation() != null
                && !qCtx.getDbExplanation().isBlank()
                ? qCtx.getDbExplanation()
                : "Chưa có lời giải thích sẵn trong hệ thống";

        // Tạo System Prompt giải thích câu hỏi
        String systemInstruction = String.format(
                Prompts.QUIZ_EXPLAIN_SYSTEM_PROMPT,
                qCtx.getQuestionText(),
                optionsStr.toString(),
                studentChoice,
                correctAnswer,
                teacherExplanation,
                pdfEvidence
        );

        // Lấy yêu cầu giải thích của học viên
        String userAsk = request.getUserQuery() != null
                && !request.getUserQuery().isBlank()
                ? request.getUserQuery()
                : "Hãy phân tích câu hỏi trắc nghiệm này, giải thích chi tiết vì sao đáp án đúng dựa trên tài liệu bài học và chỉ ra vì sao các phương án khác chưa chính xác.";

        // Gọi Gemini để giải thích câu hỏi
        GenerationResult genResult = generateContentDetailed(systemInstruction, userAsk);
        boolean aiGenerated = genResult.success();
        String reply;

        if (!aiGenerated) {
            // Sử dụng lời giải thích dự phòng kèm thông báo lỗi rõ ràng từ phía AI
            reply = fallbackQuizReasoning(
                    genResult.errorMessage(),
                    pdfEvidence,
                    teacherExplanation,
                    citations
            );
        } else {
            // Chuẩn hóa định dạng nội dung AI trả về
            reply = formatQuizMarkdown(genResult.content());

            // Lưu lời giải thích vào MySQL nếu câu hỏi chưa có lời giải thích
            if (request.getQuestionId() != null) {
                quizTool.saveExplanationIfMissing(request.getQuestionId(), reply);
            }
        }

        // Trả kết quả về Frontend
        return QueryModels.ChatResponse.builder()
                .success(true)
                .aiGenerated(aiGenerated)
                .reply(reply)
                .citations(citations)
                .lessonId(qCtx.getLessonId())
                .errorCode(genResult.errorCode())
                .errorMessage(genResult.errorMessage())
                .reasoning(aiGenerated
                        ? "Đã đọc dữ liệu PDF và đối chiếu câu hỏi trắc nghiệm để phân tích giải đáp (" + genResult.modelUsed() + ")."
                        : "Lỗi mô hình AI: " + genResult.errorMessage())
                .build();
    }

    // ==================== 6. ĐIỀU PHỐI MÔ HÌNH AI ====================

    public record GenerationResult(
            boolean success,
            String content,
            String modelUsed,
            String errorCode,
            String errorMessage
    ) {
        public static GenerationResult ok(String content, String modelUsed) {
            return new GenerationResult(true, content, modelUsed, null, null);
        }

        public static GenerationResult fail(String errorCode, String errorMessage) {
            return new GenerationResult(false, null, null, errorCode, errorMessage);
        }
    }

    // Sử dụng Gemini và tự động chuyển đổi model khi gặp lỗi
    public String generateContent(String systemInstruction, String userPrompt) {
        GenerationResult res = generateContentDetailed(systemInstruction, userPrompt);
        return res.success() ? res.content() : null;
    }

    public GenerationResult generateContentDetailed(String systemInstruction, String userPrompt) {
        return callGemini(systemInstruction, userPrompt);
    }

// ==================== 7. GỌI GEMINI API ====================

    private GenerationResult callGemini(String systemInstruction, String userPrompt) {

        // 1. Lấy API Key từ cấu hình
        String apiKey = aiProperties.getLlm().getApiKey();

        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getenv("GEMINI_API_KEY");
        }

        if (apiKey == null || apiKey.isBlank()) {
            String msg = "Chưa cấu hình API Key Gemini trong hệ thống.";
            log.warn(msg);
            return GenerationResult.fail("AI_API_KEY_MISSING", msg);
        }

        // 2. Chuẩn hóa tên model chính từ application.yaml (tránh lỗi khoảng trắng/chữ hoa như "Gemini 3.6 Flash")
        List<String> modelsToTry = new ArrayList<>();
        String primaryModel = normalizeGeminiModelId(aiProperties.getLlm().getModelName());
        if (primaryModel != null && !primaryModel.isBlank()) {
            modelsToTry.add(primaryModel);
        }

        // 3. Danh sách model Gemini dự phòng theo thứ tự tốc độ và độ ổn định
        List<String> fallbackModels = List.of(
                "gemini-3-flash-preview",
                "gemini-3.5-flash-lite",
                "gemini-flash-lite-latest",
                "gemini-3.6-flash",
                "gemini-3.8-flash",
                "gemini-3.7-flash",
                "gemini-3.1-flash-lite",
                "gemini-4-hydrogen"
        );

        for (String fallbackModel : fallbackModels) {
            if (!modelsToTry.contains(fallbackModel)) {
                modelsToTry.add(fallbackModel);
            }
        }

        // 4. Kết hợp hướng dẫn hệ thống và câu hỏi người dùng
        String combinedPrompt = systemInstruction + "\n\n[CÂU HỎI]:\n" + userPrompt;

        // 5. Tạo dữ liệu gửi đến Gemini
        Map<String, Object> body = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(
                                Map.of("text", combinedPrompt)
                        ))
                ),
                "generationConfig", Map.of(
                        "temperature", aiProperties.getLlm().getTemperature(),
                        "maxOutputTokens", aiProperties.getLlm().getMaxTokens()
                )
        );

        String jsonBody;
        try {
            jsonBody = objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            String msg = "Không thể đóng gói dữ liệu yêu cầu gửi tới mô hình AI: " + e.getMessage();
            log.error(msg);
            return GenerationResult.fail("AI_REQUEST_BUILD_ERROR", msg);
        }

        String lastErrorCode = "AI_UNAVAILABLE";
        String lastErrorMsg = "Không nhận được phản hồi từ các mô hình Gemini AI.";
        List<String> attemptedSummary = new ArrayList<>();

        // 6. Lần lượt gọi các model theo thứ tự ưu tiên
        for (int i = 0; i < modelsToTry.size(); i++) {
            String model = modelsToTry.get(i);
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";

            try {
                log.info("Đang gọi Gemini [{}] - Model {}/{}.", model, i + 1, modelsToTry.size());

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("Content-Type", "application/json")
                        .header("x-goog-api-key", apiKey)
                        .timeout(Duration.ofSeconds(15))
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> response = httpClient.send(
                        request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
                );

                int status = response.statusCode();

                if (status == 200) {
                    JsonNode root = objectMapper.readTree(response.body());
                    JsonNode candidates = root.path("candidates");

                    if (candidates.isArray() && candidates.size() > 0) {
                        JsonNode parts = candidates.get(0).path("content").path("parts");
                        StringBuilder result = new StringBuilder();
                        for (JsonNode part : parts) {
                            if (part.has("text") && !part.path("thought").asBoolean(false)) {
                                result.append(part.path("text").asText());
                            }
                        }

                        if (!result.toString().isBlank()) {
                            log.info("Gemini [{}] sinh câu trả lời thành công.", model);
                            return GenerationResult.ok(result.toString().trim(), model);
                        }
                    }

                    String finishReason = candidates.isArray() && candidates.size() > 0
                            ? candidates.get(0).path("finishReason").asText("")
                            : root.path("promptFeedback").path("blockReason").asText("");
                    lastErrorCode = "AI_EMPTY_RESPONSE";
                    lastErrorMsg = "Mô hình AI [" + model + "] không trả về văn bản"
                            + (!finishReason.isBlank() ? " (Lý do: " + finishReason + ")" : ".");
                    attemptedSummary.add(model + ": empty");
                    log.warn(lastErrorMsg);
                    continue;
                }

                String apiErrDetail = extractGeminiApiError(response.body());

                if (status == 401 || status == 403) {
                    String authMsg = "API Key Gemini không hợp lệ, hết hạn hoặc bị từ chối quyền truy cập (HTTP "
                            + status + ")" + (!apiErrDetail.isBlank() ? ": " + apiErrDetail : ".");
                    log.warn("Gemini [{}] HTTP {} - {}", model, status, authMsg);
                    return GenerationResult.fail("AI_API_KEY_INVALID", authMsg);
                }

                if (status == 503 || status == 500 || status == 502 || status == 504) {
                    lastErrorCode = "AI_OVERLOADED";
                    lastErrorMsg = "Mô hình AI đang quá tải hoặc tạm thời gián đoạn (HTTP " + status + ").";
                } else if (status == 429) {
                    lastErrorCode = "AI_QUOTA_EXCEEDED";
                    lastErrorMsg = "API AI đã vượt giới hạn lượt gọi / hết hạn mức quota (HTTP 429).";
                } else if (status == 404) {
                    lastErrorCode = "AI_MODEL_NOT_FOUND";
                    lastErrorMsg = "Mô hình AI '" + model + "' không tồn tại hoặc đã ngừng hỗ trợ (HTTP 404).";
                } else if (status == 400) {
                    lastErrorCode = "AI_BAD_REQUEST";
                    lastErrorMsg = "Yêu cầu gửi tới AI không hợp lệ (HTTP 400)"
                            + (!apiErrDetail.isBlank() ? ": " + apiErrDetail : ".");
                } else {
                    lastErrorCode = "AI_HTTP_" + status;
                    lastErrorMsg = "Mô hình AI trả về lỗi HTTP " + status
                            + (!apiErrDetail.isBlank() ? ": " + apiErrDetail : ".");
                }

                attemptedSummary.add(model + " (HTTP " + status + ")");
                log.warn("Gemini [{}] HTTP {} - Chi tiết: {}", model, status, response.body());

                if (i < modelsToTry.size() - 1) {
                    log.warn("Tự động chuyển từ [{}] sang [{}].", model, modelsToTry.get(i + 1));
                    Thread.sleep(400);
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Quá trình gọi Gemini bị gián đoạn.");
                return GenerationResult.fail("AI_INTERRUPTED", "Quá trình xử lý câu hỏi AI bị gián đoạn.");

            } catch (java.net.http.HttpTimeoutException e) {
                lastErrorCode = "AI_TIMEOUT";
                lastErrorMsg = "Kết nối tới mô hình AI quá thời gian chờ (timeout 15s).";
                attemptedSummary.add(model + " (Timeout)");
                log.warn("Gemini [{}] quá thời gian chờ (Timeout).", model);

            } catch (java.io.IOException e) {
                lastErrorCode = "AI_NETWORK_ERROR";
                lastErrorMsg = "Không thể kết nối mạng tới máy chủ Gemini AI (" + e.getMessage() + ").";
                attemptedSummary.add(model + " (IOException)");
                log.warn("Lỗi kết nối Gemini [{}]: {}", model, e.getMessage());

            } catch (Exception e) {
                lastErrorCode = "AI_CONFIG_OR_RUNTIME_ERROR";
                lastErrorMsg = "Lỗi khi gọi mô hình AI [" + model + "]: " + e.getMessage();
                attemptedSummary.add(model + " (" + e.getClass().getSimpleName() + ")");
                log.error("Lỗi khi xử lý Gemini [{}]: {}", model, e.getMessage());
            }
        }

        String finalMsg = lastErrorMsg + (attemptedSummary.isEmpty()
                ? ""
                : " [Đã thử: " + String.join(", ", attemptedSummary) + "]");
        log.error("Tất cả model Gemini đều gọi thất bại: {}", finalMsg);
        return GenerationResult.fail(lastErrorCode, finalMsg);
    }

    private String normalizeGeminiModelId(String rawModel) {
        if (rawModel == null || rawModel.isBlank()) return null;
        String clean = rawModel.trim().toLowerCase();
        if (clean.startsWith("models/")) {
            clean = clean.substring("models/".length());
        }
        return clean.replaceAll("\\s+", "-");
    }

    private String extractGeminiApiError(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) return "";
        try {
            JsonNode errMsg = objectMapper.readTree(responseBody).path("error").path("message");
            if (!errMsg.isMissingNode() && !errMsg.asText("").isBlank()) {
                return errMsg.asText().trim();
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    // ==================== 8. PHẢN HỒI DỰ PHÒNG CHO BÀI HỌC ====================

    public static String cleanMarkdownSymbols(String text) {
        if (text == null) return "";
        return text.replace("**", "")
                .replace("*", "")
                .replace("###", "")
                .replace("##", "")
                .replace("#", "")
                .replace("!", "")
                .replace("`", "")
                .replaceAll("(?m)^\\s*[-+*]\\s+", "")
                .replaceAll("(?m)^\\s*>\\s+", "")
                .trim();
    }

    private String fallbackLessonReasoning(
            String errorMessage,
            String context) {

        StringBuilder sb = new StringBuilder();
        String reason = (errorMessage != null && !errorMessage.isBlank())
                ? errorMessage
                : "Không nhận được phản hồi từ mô hình AI.";

        sb.append("Hệ thống AI tạm thời không thể phản hồi: ").append(reason);

        // Nếu vẫn trích xuất được nội dung PDF liên quan thì đính kèm cho học viên tham khảo tạm thời
        String cleanContext = sanitizeContext(context);
        if (!cleanContext.isBlank()) {
            sb.append("\n\nKiến thức liên quan được trích xuất từ tài liệu của khóa học:\n\n");
            sb.append(cleanContext);
        }

        return cleanMarkdownSymbols(sb.toString().trim());
    }

    // ==================== 9. LÀM SẠCH NỘI DUNG TÀI LIỆU ====================

    private String sanitizeContext(String context) {
        if (context == null || context.isBlank()
                || context.contains("Không tìm thấy nội dung PDF")
                || context.contains("Chưa tìm thấy đoạn nội dung PDF")
                || context.contains("Không có trích đoạn PDF khớp")) {
            return "";
        }

        if (PdfLoader.isGarbageText(context)) {
            return "";
        }

        String cleaned = context.replaceAll("\r\n|\r", "\n")
                .replaceAll("[ \t]+", " ")
                .replaceAll("\n\\s*\n+", "\n\n")
                .trim();

        if (cleaned.length() > 500) {
            cleaned = cleaned.substring(0, 500) + "...";
        }

        return cleaned;
    }

    // ==================== 10. PHẢN HỒI DỰ PHÒNG CHO TRẮC NGHIỆM ====================

    private String fallbackQuizReasoning(
            String errorMessage,
            String evidence,
            String teacherExplanation,
            List<QueryModels.CitationItem> citations) {

        StringBuilder sb = new StringBuilder();
        String reason = (errorMessage != null && !errorMessage.isBlank())
                ? errorMessage
                : "Dịch vụ AI hiện đang tạm thời không khả dụng.";

        sb.append("### Lỗi từ phía mô hình AI\n")
          .append(reason)
          .append("\n\n");

        if (teacherExplanation != null
                && !teacherExplanation.isBlank()
                && !teacherExplanation.contains("Chưa có lời giải thích")) {

            sb.append("**Lời giải thích từ hệ thống:**\n")
                    .append(teacherExplanation.trim())
                    .append("\n\n");
        }

        String cleanEvidence = sanitizeContext(evidence);
        if (!cleanEvidence.isBlank()) {
            sb.append("**Kiến thức đối chiếu từ tài liệu bài giảng:**\n")
                    .append(cleanEvidence.trim())
                    .append("\n\n");
        }

        if (citations != null && !citations.isEmpty()) {
            sb.append("**Nguồn tài liệu PDF tham khảo:**\n");
            for (QueryModels.CitationItem c : citations) {
                sb.append(String.format(
                        "- Tài liệu: `%s` (Trang %s)\n",
                        c.getSource(),
                        c.getPage()
                ));
            }
        }

        return sb.toString().trim();
    }

    // ==================== 11. CHUẨN HÓA NỘI DUNG MARKDOWN ====================

    private String formatQuizMarkdown(String text) {
        if (text == null) return "";

        return text.replaceAll("\r\n|\r", "\n").trim();
    }
}