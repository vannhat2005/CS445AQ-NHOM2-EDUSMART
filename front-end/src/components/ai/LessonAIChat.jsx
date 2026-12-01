import React, { memo, useCallback, useState, useRef, useEffect } from "react";
import { aiChatService } from "../../services/aiChatService";

// Helper hiển thị câu trả lời ngắn gọn, sạch sẽ, không ký tự markdown (*, !, #)
function FormattedMessage({ text }) {
  if (!text) return null;

  // Loại bỏ các ký tự *, !, #, backticks, gạch đầu dòng nếu còn sót lại
  const clean = text
    .replace(/[*#!`]/g, "")
    .replace(/^>+\s*/gm, "")
    .replace(/^[-+*]\s+/gm, "")
    .trim();

  const lines = clean.split("\n");

  return (
    <div className="space-y-1.5 text-sm leading-relaxed text-slate-800 break-words">
      {lines.map((line, idx) => {
        const trimmed = line.trim();
        if (!trimmed) {
          return <div key={idx} className="h-1.5" />;
        }
        return <p key={idx}>{trimmed}</p>;
      })}
    </div>
  );
}

// Tách danh sách tin nhắn với React.memo để khi người dùng gõ từng ký tự ở ô nhập không gây render lại luồng tin nhắn
const MessageList = memo(function MessageList({ messages, loading, onRetry, scrollContainerRef }) {
  return (
    <div
      ref={scrollContainerRef}
      style={{ overflowAnchor: "none" }}
      className="flex-1 min-h-0 overflow-y-auto overscroll-contain p-3.5 space-y-3"
    >
      {messages.map((m, idx) => {
        const isUser = m.role === "user";
        return (
          <div
            key={idx}
            className={`flex flex-col ${isUser ? "items-end" : "items-start"}`}
          >
            <div
              className={`max-w-[88%] rounded-2xl p-3 shadow-2xs ${
                isUser
                  ? "bg-blue-600 text-white rounded-tr-xs"
                  : m.isError
                    ? "bg-red-50 border border-red-200 text-red-900 rounded-tl-xs"
                    : "bg-white border border-slate-200 text-slate-800 rounded-tl-xs"
              }`}
            >
              {isUser ? (
                <p className="text-sm font-medium whitespace-pre-wrap">{m.content}</p>
              ) : (
                <div>
                  {m.isError && (
                    <div className="mb-1.5 flex items-center gap-1.5 text-xs font-bold text-red-700">
                      <span className="material-symbols-outlined text-[16px]">error_outline</span>
                      <span>Thông báo lỗi từ hệ thống AI</span>
                    </div>
                  )}
                  <FormattedMessage text={m.content} />

                  {m.isError && m.retryText && !loading && (
                    <div className="mt-2 pt-2 border-t border-red-200/70">
                      <button
                        type="button"
                        onClick={() => onRetry(m.retryText)}
                        className="inline-flex items-center gap-1 rounded-lg bg-red-600 hover:bg-red-700 px-3 py-1 text-xs font-semibold text-white transition cursor-pointer"
                      >
                        <span className="material-symbols-outlined text-[14px]">refresh</span>
                        Thử hỏi lại
                      </button>
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        );
      })}

      {/* Loading Bubble */}
      {loading && (
        <div className="flex items-start gap-2">
          <div className="bg-white border border-slate-200 rounded-2xl rounded-tl-xs p-3 shadow-2xs flex items-center gap-2 text-slate-500 text-sm">
            <span className="w-2 h-2 rounded-full bg-blue-600 animate-bounce"></span>
            <span className="w-2 h-2 rounded-full bg-blue-600 animate-bounce [animation-delay:0.2s]"></span>
            <span className="w-2 h-2 rounded-full bg-blue-600 animate-bounce [animation-delay:0.4s]"></span>
            <span className="text-xs text-slate-600 font-medium ml-1">AI đang đối chiếu dữ liệu khóa học...</span>
          </div>
        </div>
      )}
    </div>
  );
});

export default function LessonAIChat({ lessonId, courseId, lessonTitle, chapterTitle, courseTitle }) {
  const [messages, setMessages] = useState([]);
  const [input, setInput] = useState("");
  const [loading, setLoading] = useState(false);
  const scrollContainerRef = useRef(null);
  const isFirstLoadRef = useRef(true);
  const inputRef = useRef(input);
  const messagesRef = useRef(messages);
  const loadingRef = useRef(loading);

  inputRef.current = input;
  messagesRef.current = messages;
  loadingRef.current = loading;

  // Khởi tạo và tải lịch sử chat từ MongoDB
  useEffect(() => {
    let isMounted = true;
    isFirstLoadRef.current = true;
    const greeting = {
      role: "assistant",
      content: `Xin chào. Tôi là Trợ lý AI EduSmart của khóa học ${courseTitle || ""}${chapterTitle ? ` - ${chapterTitle}` : ""}${lessonTitle ? ` - ${lessonTitle}` : ""}. Bạn hãy đặt câu hỏi về bài giảng, tài liệu PDF hoặc thông tin khóa học nhé.`,
    };

    if (!lessonId) {
      setMessages([greeting]);
      return;
    }

    aiChatService
      .getLessonHistory(lessonId)
      .then((history) => {
        if (!isMounted) return;
        if (Array.isArray(history) && history.length > 0) {
          const loadedMessages = history
            .filter((h) => {
              const text = h.messageContent || "";
              // Loại trừ hoàn toàn các tin nhắn giải thích Quiz nếu có lẫn vào
              return (
                !text.includes("Giải thích ngắn gọn 2-3 câu vì sao đáp án đúng") &&
                !text.includes("không dùng các ký tự markdown như") &&
                text !== "Kiểm tra giúp phát hiện và sửa lỗi." &&
                text !== "Đây là kiến thức nền tảng được trình bày trong chương."
              );
            })
            .map((h) => ({
              role:
                (h.messageRole || "").toLowerCase() === "user"
                  ? "user"
                  : "assistant",
              content: (h.messageContent || "").replace(/[*#!`]/g, "").trim(),
              createdAt: h.createdAt,
            }));
          setMessages([greeting, ...loadedMessages]);
        } else {
          setMessages([greeting]);
        }
      })
      .catch(() => {
        if (isMounted) setMessages([greeting]);
      });

    return () => {
      isMounted = false;
    };
  }, [lessonId, lessonTitle, chapterTitle, courseTitle]);

  // Chỉ cuộn bên trong vùng tin nhắn (không dùng scrollIntoView để tránh giật trang web bên ngoài)
  useEffect(() => {
    const el = scrollContainerRef.current;
    if (!el) return;
    if (isFirstLoadRef.current) {
      el.scrollTop = el.scrollHeight;
      if (messages.length > 0) {
        isFirstLoadRef.current = false;
      }
      return;
    }
    el.scrollTop = el.scrollHeight;
  }, [messages.length, loading]);

  const handleSendMessage = useCallback(async (textToSend) => {
    const text = (typeof textToSend === "string" ? textToSend : inputRef.current).trim();
    if (!text || loadingRef.current) return;

    const userMsg = { role: "user", content: text };
    setMessages((prev) => [...prev, userMsg]);
    if (typeof textToSend !== "string") {
      setInput("");
    }
    setLoading(true);

    try {
      // Lọc lịch sử hội thoại gửi lên backend
      const history = messagesRef.current.slice(-6).map((m) => ({
        role: m.role,
        content: m.content,
      }));

      const response = await aiChatService.chatLesson({
        message: text,
        lessonId,
        courseId,
        history,
      });

      const isAiError = response?.aiGenerated === false || response?.success === false || Boolean(response?.errorMessage);
      const rawReply = response?.reply || "Thông tin này hiện chưa có trong dữ liệu khóa học hoặc tài liệu bài giảng.";
      const cleanReply = rawReply.replace(/[*#!`]/g, "").trim();

      const aiMsg = {
        role: "assistant",
        content: cleanReply,
        isError: isAiError,
        errorMessage: response?.errorMessage || null,
        retryText: isAiError ? text : null,
      };

      setMessages((prev) => [...prev, aiMsg]);
    } catch (err) {
      console.error("Lỗi hỏi AI trong bài học:", err);
      const serverError =
        err?.response?.data?.errorMessage ||
        err?.response?.data?.reply ||
        err?.response?.data?.message ||
        err?.message ||
        "Đã có lỗi khi kết nối tới dịch vụ AI. Vui lòng thử lại sau.";

      const errorMsg = {
        role: "assistant",
        content: serverError,
        isError: true,
        errorMessage: serverError,
        retryText: text,
      };
      setMessages((prev) => [...prev, errorMsg]);
    } finally {
      setLoading(false);
    }
  }, [lessonId, courseId]);

  const handleResetChat = async () => {
    if (lessonId) {
      await aiChatService.clearLessonHistory(lessonId);
    }
    setMessages([
      {
        role: "assistant",
        content: `Cuộc trò chuyện đã được làm mới. Hãy đặt câu hỏi về bài học hoặc tài liệu khóa học.`,
        citations: [],
      },
    ]);
  };

  return (
    <div className="flex flex-col h-[460px] max-h-[calc(100vh-190px)] min-h-[360px] bg-slate-50 rounded-b-2xl overflow-hidden border-t border-slate-200">
      {/* Header */}
      <div className="bg-white px-4 py-2.5 border-b border-slate-200 flex items-center justify-between shadow-2xs shrink-0">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="w-8 h-8 rounded-xl bg-gradient-to-tr from-blue-600 to-indigo-600 text-white flex items-center justify-center shadow-xs shrink-0">
            <span className="material-symbols-outlined text-[18px]">smart_toy</span>
          </div>
          <div className="min-w-0">
            <h4 className="font-bold text-slate-900 text-sm leading-tight flex items-center gap-1.5">
              <span>EduSmart AI Assistant</span>
              <span className="w-2 h-2 rounded-full bg-emerald-500 animate-pulse shrink-0"></span>
            </h4>
            <span className="text-[11px] text-slate-500 font-medium truncate block">
              {chapterTitle ? `${chapterTitle} • Trợ lý khóa học` : "Hỏi đáp thông tin & tài liệu khóa học"}
            </span>
          </div>
        </div>

        <button
          onClick={handleResetChat}
          title="Xóa đoạn chat làm mới"
          type="button"
          className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100 transition-colors cursor-pointer shrink-0"
        >
          <span className="material-symbols-outlined text-[18px]">refresh</span>
        </button>
      </div>

      {/* Messages Scroll Area */}
      <MessageList
        messages={messages}
        loading={loading}
        onRetry={handleSendMessage}
        scrollContainerRef={scrollContainerRef}
      />

      {/* Input Box */}
      <div className="p-3 bg-white border-t border-slate-200 flex items-center gap-2 shrink-0">
        <input
          type="text"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter" && !e.shiftKey) {
              e.preventDefault();
              handleSendMessage();
            }
          }}
          disabled={loading}
          placeholder="Đặt câu hỏi về bài học hoặc khóa học..."
          className="flex-1 h-10 bg-slate-50 border border-slate-200 rounded-xl px-3.5 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:bg-white disabled:opacity-60"
        />

        <button
          type="button"
          onClick={() => handleSendMessage()}
          disabled={!input.trim() || loading}
          className="w-10 h-10 rounded-xl bg-blue-600 hover:bg-blue-700 text-white flex items-center justify-center shrink-0 shadow-sm disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
        >
          <span className="material-symbols-outlined text-[18px]">send</span>
        </button>
      </div>
    </div>
  );
}
