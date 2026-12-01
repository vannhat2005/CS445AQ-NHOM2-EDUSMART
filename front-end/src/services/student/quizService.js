import api from "../api";

const unwrap = (response) => {
  if (response.data?.code !== 1000) {
    throw new Error(response.data?.message || "Không thể tải dữ liệu bài kiểm tra");
  }
  return response.data.result;
};

const rethrowApiError = (error, fallbackMessage) => {
  if (
    error?.code === "ERR_CANCELED" ||
    error?.name === "CanceledError" ||
    error?.name === "AbortError"
  ) {
    throw error;
  }
  const message =
    error?.response?.data?.message ||
    error?.message ||
    fallbackMessage;
  const wrapped = new Error(message);
  wrapped.status = error?.response?.status;
  wrapped.code = error?.response?.data?.code;
  throw wrapped;
};

/**
 * Lấy chi tiết đề thi trắc nghiệm (câu hỏi, phương án, thời lượng, tiêu đề, hoặc kết quả nếu đã làm)
 * @param {number|string} quizId
 * @param {AbortSignal} [signal]
 */
export const getStudentQuizDetail = async (quizId, signal) => {
  try {
    return unwrap(await api.get(`/student/quizzes/${quizId}`, { signal }));
  } catch (error) {
    rethrowApiError(error, "Không thể tải đề kiểm tra");
  }
};

/**
 * Lấy lại kết quả bài kiểm tra đã nộp trước đó
 * @param {number|string} quizId
 * @param {AbortSignal} [signal]
 */
export const getStudentQuizResult = async (quizId, signal) => {
  try {
    return unwrap(await api.get(`/student/quizzes/${quizId}/result`, { signal }));
  } catch (error) {
    rethrowApiError(error, "Không thể tải kết quả bài kiểm tra");
  }
};

/**
 * Nộp bài kiểm tra trắc nghiệm
 * @param {number|string} quizId
 * @param {object} payload - { timeSpentSeconds, answers: { [questionId]: answerId } }
 */
export const submitStudentQuiz = async (quizId, payload) => {
  try {
    return unwrap(await api.post(`/student/quizzes/${quizId}/submit`, payload));
  } catch (error) {
    rethrowApiError(error, "Không thể nộp bài kiểm tra");
  }
};
