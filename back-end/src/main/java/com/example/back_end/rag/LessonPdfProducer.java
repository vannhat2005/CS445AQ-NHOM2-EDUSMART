package com.example.back_end.rag;

import com.example.back_end.config.AIProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class LessonPdfProducer {

    private final AIProperties aiProperties;
    private final ObjectMapper objectMapper;
    private final org.springframework.beans.factory.ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final PdfLoader pdfLoader;
    private final VectorDb vectorDb;

    public void publishPdfUploadedEvent(String fileName, Integer lessonId, Integer courseId) {
        if (fileName == null || !fileName.toLowerCase().endsWith(".pdf")) {
            return;
        }

        LessonPdfEvent event = LessonPdfEvent.builder()
                .fileName(fileName)
                .lessonId(lessonId)
                .courseId(courseId)
                .eventType("UPLOADED")
                .timestamp(System.currentTimeMillis())
                .build();

        boolean kafkaSent = false;
        Boolean kafkaEnabled = aiProperties.getKafka() != null ? aiProperties.getKafka().getEnabled() : false;

        if (Boolean.TRUE.equals(kafkaEnabled)) {
            KafkaTemplate<String, String> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
            if (kafkaTemplate != null) {
                try {
                    String topic = aiProperties.getKafka().getTopic();
                    String json = objectMapper.writeValueAsString(event);
                    log.info("[Kafka Producer] Đang gửi sự kiện upload PDF tới topic '{}': {}", topic, json);

                    kafkaTemplate.send(topic, String.valueOf(lessonId), json)
                            .whenComplete((result, ex) -> {
                                if (ex != null) {
                                    log.warn("[Kafka Producer] Gửi sự kiện Kafka thất bại ({}). Kích hoạt băm trực tiếp dự phòng.", ex.getMessage());
                                    triggerDirectIngest(fileName, lessonId, courseId);
                                } else {
                                    log.info("[Kafka Producer] Gửi sự kiện thành công tới partition {} offset {}",
                                            result.getRecordMetadata().partition(),
                                            result.getRecordMetadata().offset());
                                }
                            });
                    kafkaSent = true;
                } catch (Exception e) {
                    log.warn("[Kafka Producer] Không thể gửi message tới Kafka broker: {}. Kích hoạt xử lý ngầm dự phòng.", e.getMessage());
                }
            } else {
                log.info("[Kafka Producer] KafkaTemplate chưa khởi tạo. Kích hoạt xử lý ngầm dự phòng.");
            }
        }

        // Nếu Kafka chưa bật hoặc broker chưa sẵn sàng, xử lý bất đồng bộ ngầm dự phòng
        if (!kafkaSent) {
            triggerDirectIngest(fileName, lessonId, courseId);
        }
    }

    public File findPdfFile(String fileName) {
        if (fileName == null || fileName.isBlank()) return null;
        String cleanName = fileName.contains("/") ? fileName.substring(fileName.lastIndexOf('/') + 1) : fileName;

        List<File> candidates = List.of(
                new File(aiProperties.getRag().getUploadDir(), cleanName),
                new File("uploads/pdfs", cleanName),
                new File("back-end/uploads/pdfs", cleanName),
                new File("uploads/lesson-contents", cleanName),
                new File("back-end/uploads/lesson-contents", cleanName),
                new File("../uploads/pdfs", cleanName),
                new File("../back-end/uploads/pdfs", cleanName)
        );

        for (File f : candidates) {
            if (f.exists() && f.isFile()) {
                return f;
            }
        }
        return null;
    }

    public int ingestPdfSync(File pdfFile, Integer lessonId, Integer courseId) {
        if (pdfFile == null || !pdfFile.exists()) return 0;
        try {
            List<PdfLoader.ChunkItem> chunks = pdfLoader.loadAndChunkPdf(
                    pdfFile,
                    lessonId,
                    courseId,
                    aiProperties.getRag().getChunkSize(),
                    aiProperties.getRag().getChunkOverlap()
            );
            int saved = vectorDb.upsertChunks(chunks);
            log.info("[RAG Ingest] Đã băm {} chunks từ file {} và lưu vào Vector Store.", saved, pdfFile.getName());
            return saved;
        } catch (Exception e) {
            log.error("[RAG Ingest] Lỗi khi xử lý file {}: {}", pdfFile.getName(), e.getMessage(), e);
            return 0;
        }
    }

    public void triggerDirectIngest(String fileName, Integer lessonId, Integer courseId) {
        CompletableFuture.runAsync(() -> {
            File pdfFile = findPdfFile(fileName);
            if (pdfFile == null) {
                log.warn("[Direct Ingest Fallback] Không tìm thấy file PDF '{}' trong các thư mục uploads.", fileName);
                return;
            }
            ingestPdfSync(pdfFile, lessonId, courseId);
        });
    }
}
