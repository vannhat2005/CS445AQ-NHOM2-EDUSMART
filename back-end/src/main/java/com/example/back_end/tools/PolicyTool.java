package com.example.back_end.tools;

import com.example.back_end.rag.LessonPdfProducer;
import com.example.back_end.rag.VectorDb;
import com.example.back_end.repository.LessonContentRepository;
import org.springframework.stereotype.Component;

/**
 * PolicyTool - Tương thích cấu trúc hiển thị theo kiến trúc tham khảo.
 * Kế thừa / ủy nhiệm cho LessonTool để tra cứu kiến thức và quy định học tập.
 */
@Component
public class PolicyTool extends LessonTool {

    public PolicyTool(VectorDb vectorDb,
                      SqlTool sqlTool,
                      LessonContentRepository lessonContentRepository,
                      LessonPdfProducer lessonPdfProducer) {
        super(vectorDb, sqlTool, lessonContentRepository, lessonPdfProducer);
    }
}
