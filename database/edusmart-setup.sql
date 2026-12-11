-- EDUSMART | MySQL 8.0 | Tạo DB, bảng và dữ liệu demo từ đầu.
-- Chạy một lần trên MySQL dành riêng cho phát triển với schema edusmart_db chưa có bảng.
-- Dừng thực thi khi Workbench báo lỗi. File không xóa DB hoặc bảng.
-- Tài khoản mẫu: admin, instructor, student, student1. Mật khẩu demo: 12345678.
-- Tệp ảnh, video, PDF được phục vụ từ back-end/uploads.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS edusmart_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE edusmart_db;

-- PHẦN 1. CẤU TRÚC CSDL
-- 1. Bảng Vai trò người dùng (Roles)
CREATE TABLE Roles (
    role_id INT AUTO_INCREMENT PRIMARY KEY,
    role_name VARCHAR(255) NOT NULL UNIQUE
) ENGINE=InnoDB;

-- 2. Bảng Tài khoản người dùng (Users)
CREATE TABLE Users (
    user_id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    avatar_url VARCHAR(255),
    role_id INT,
    status ENUM('Active', 'Inactive', 'Unverified') DEFAULT 'Unverified',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (role_id) REFERENCES Roles(role_id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- 3. Bảng Quản lý mã OTP khôi phục mật khẩu (Password_Reset_Tokens)
CREATE TABLE Password_Reset_Tokens (
    token_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    otp_hash VARCHAR(255) NOT NULL,
    expires_at DATETIME NOT NULL,
    used_at DATETIME NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES Users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 4. Bảng Danh mục khóa học (Categories)
CREATE TABLE Categories (
    category_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    status BOOLEAN DEFAULT TRUE
) ENGINE=InnoDB;

-- 5. Bảng Khóa học (Courses)
CREATE TABLE Courses (
    course_id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    learning_outcomes JSON,
    price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    image_url VARCHAR(255),
    instructor_id INT,
    category_id INT,
    status ENUM('Draft', 'Published', 'Hidden') DEFAULT 'Draft',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (instructor_id) REFERENCES Users(user_id) ON DELETE SET NULL,
    FOREIGN KEY (category_id) REFERENCES Categories(category_id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- 6. Bảng Chương học (Chapters)
CREATE TABLE Chapters (
    chapter_id INT AUTO_INCREMENT PRIMARY KEY,
    course_id INT NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    order_num INT NOT NULL,
    status ENUM('Active', 'Inactive') DEFAULT 'Active',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (course_id) REFERENCES Courses(course_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 7. Bảng Bài học (Lessons)
CREATE TABLE Lessons (
    lesson_id INT AUTO_INCREMENT PRIMARY KEY,
    chapter_id INT NOT NULL,
    title VARCHAR(255) NOT NULL,
    order_num INT NOT NULL,
    status ENUM('Active', 'Inactive') DEFAULT 'Active',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (chapter_id) REFERENCES Chapters(chapter_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 8. Bảng Nội dung bài học (LessonContents)
CREATE TABLE LessonContents (
    content_id INT AUTO_INCREMENT PRIMARY KEY,
    lesson_id INT NOT NULL,
    title VARCHAR(255) NOT NULL,
    content_type ENUM('Text', 'Video', 'PDF') NOT NULL,
    content_data TEXT,
    order_num INT NOT NULL,
    status ENUM('Active', 'Inactive') DEFAULT 'Active',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (lesson_id) REFERENCES Lessons(lesson_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 9. Bảng Đăng ký khóa học (CourseRegistrations)
CREATE TABLE CourseRegistrations (
    registration_id INT AUTO_INCREMENT PRIMARY KEY,
    enrollment_code VARCHAR(50) NOT NULL UNIQUE,
    user_id INT NOT NULL,
    course_id INT NOT NULL,
    total_amount DECIMAL(10,2) NOT NULL,
    status ENUM('Pending', 'Paid', 'Failed') DEFAULT 'Pending',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES Users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (course_id) REFERENCES Courses(course_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 10. Bảng Giao dịch thanh toán (PaymentTransactions)
CREATE TABLE PaymentTransactions (
    payment_id INT AUTO_INCREMENT PRIMARY KEY,
    registration_id INT NOT NULL,
    app_trans_id VARCHAR(50) NULL,
    order_id VARCHAR(100),
    gateway_transaction_id VARCHAR(100),
    payment_url TEXT,
    deeplink TEXT,
    zalopay_trans_id VARCHAR(50),
    payment_method ENUM('MoMo', 'ZaloPay') NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    qr_code TEXT,
    status ENUM('Pending', 'Success', 'Failed') DEFAULT 'Pending',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_payment_method_order UNIQUE (payment_method, order_id),
    FOREIGN KEY (registration_id) REFERENCES CourseRegistrations(registration_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 11. Bảng Bài kiểm tra (Quizzes)
CREATE TABLE Quizzes (
    quiz_id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    lesson_id INT NULL,
    chapter_id INT NULL,
    time_limit INT, -- Thời gian làm bài (phút)
    passing_score DECIMAL(4,2) NULL,
    status ENUM('Draft', 'Published') DEFAULT 'Draft',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (lesson_id) REFERENCES Lessons(lesson_id) ON DELETE CASCADE,
    FOREIGN KEY (chapter_id) REFERENCES Chapters(chapter_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 12. Bảng Câu hỏi (Questions)
CREATE TABLE Questions (
    question_id INT AUTO_INCREMENT PRIMARY KEY,
    quiz_id INT NOT NULL,
    content TEXT NOT NULL,
    explanation TEXT,
    is_ai_generated BOOLEAN DEFAULT FALSE,
    status ENUM('Draft', 'Published') DEFAULT 'Draft',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (quiz_id) REFERENCES Quizzes(quiz_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 13. Bảng Phương án trả lời (Answers)
CREATE TABLE Answers (
    answer_id INT AUTO_INCREMENT PRIMARY KEY,
    question_id INT NOT NULL,
    content TEXT NOT NULL,
    is_correct BOOLEAN DEFAULT FALSE,
    FOREIGN KEY (question_id) REFERENCES Questions(question_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 14. Bảng Kết quả bài kiểm tra (QuizResults)
CREATE TABLE QuizResults (
    result_id INT AUTO_INCREMENT PRIMARY KEY,
    quiz_id INT NOT NULL,
    student_id INT NOT NULL,
    attempt_number INT NOT NULL,
    score DECIMAL(4,2) NOT NULL,
    status ENUM('Pass', 'Fail') NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    submitted_at DATETIME,
    FOREIGN KEY (quiz_id) REFERENCES Quizzes(quiz_id) ON DELETE CASCADE,
    FOREIGN KEY (student_id) REFERENCES Users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 15. Bảng Câu trả lời của học viên (StudentAnswers)
CREATE TABLE StudentAnswers (
    detail_id INT AUTO_INCREMENT PRIMARY KEY,
    result_id INT NOT NULL,
    question_id INT NOT NULL,
    selected_answer_id INT,
    is_correct BOOLEAN NOT NULL,
    FOREIGN KEY (result_id) REFERENCES QuizResults(result_id) ON DELETE CASCADE,
    FOREIGN KEY (question_id) REFERENCES Questions(question_id) ON DELETE CASCADE,
    FOREIGN KEY (selected_answer_id) REFERENCES Answers(answer_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 16. Bảng Lịch sử trò chuyện với AI (AIChatHistories)
CREATE TABLE AIChatHistories (
    chat_id INT AUTO_INCREMENT PRIMARY KEY,
    result_id INT NULL,
    lesson_id INT NULL,
    message_role ENUM('User', 'AI') NOT NULL,
    message_content TEXT NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (result_id) REFERENCES QuizResults(result_id) ON DELETE CASCADE,
    FOREIGN KEY (lesson_id) REFERENCES Lessons(lesson_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 17. Bảng Đánh giá khóa học (Reviews)
CREATE TABLE Reviews (
    review_id INT AUTO_INCREMENT PRIMARY KEY,
    course_id INT NOT NULL,
    student_id INT NOT NULL,
    rating TINYINT NOT NULL CHECK (rating >= 1 AND rating <= 5),
    comment TEXT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (course_id) REFERENCES Courses(course_id) ON DELETE CASCADE,
    FOREIGN KEY (student_id) REFERENCES Users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Phiên đăng nhập dùng backend để cấp token. Bảng khởi tạo rỗng.
CREATE TABLE RefreshTokens (
    refresh_token_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at DATETIME(6) NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    INDEX idx_refresh_token_user (user_id),
    FOREIGN KEY (user_id) REFERENCES Users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- PHẦN 2. DỮ LIỆU MẪU
START TRANSACTION;
SET @seed_time = NOW();

-- 2.1. Vai trò và tài khoản demo
INSERT INTO Roles (role_id, role_name) VALUES
    (1, 'Admin'),
    (2, 'Instructor'),
    (3, 'Student');

INSERT INTO Users (user_id, username, password_hash, full_name, email, avatar_url, role_id, status, created_at, updated_at) VALUES
    (1, 'admin', '$2a$10$pqXe3zpNa97WOWw1NDNYUOHtFIBFJrjV1N7cGnGD3uI.6ce7W.kCC', 'Quản trị viên', 'admin@edusmart.local', NULL, 1, 'Active', @seed_time, @seed_time),
    (2, 'instructor', '$2a$10$o1dNekIC8wwH3FY3LjrAMeeuZh3YdayaK/G/P3LQEQqH3T97HTTEi', 'Giảng viên EduSmart', 'instructor@edusmart.local', NULL, 2, 'Active', @seed_time, @seed_time),
    (3, 'student', '$2a$10$8NXEwqYFKliO4w58HSA0e.XVg.Dz12edgwO/J0AGbg.qPHQvebIb.', 'Học viên EduSmart', 'student@edusmart.local', NULL, 3, 'Active', @seed_time, @seed_time),
    (4, 'student1', '$2a$10$HyXNUr7moJfPa.klLKXDreAErCuDMAgIeCu4lpBW43C6TBD.Ugfwm', 'Học viên EduSmart', 'student1@edusmart.local', NULL, 3, 'Active', @seed_time, @seed_time);

INSERT INTO Password_Reset_Tokens (user_id, otp_hash, expires_at, used_at, created_at) VALUES
    (3, 'edusmart-demo-expired-otp-record', '2024-01-01 08:05:00', '2024-01-01 08:02:00', '2024-01-01 08:00:00');

-- 2.2. Danh mục, khóa học, chương, bài học và nội dung
INSERT INTO Categories (category_id, name, description, status) VALUES
    (1, 'Lập trình', 'Nhóm khóa học về lập trình.', 1),
    (2, 'Phát triển web', 'Nhóm khóa học về phát triển web.', 1),
    (3, 'Cơ sở dữ liệu', 'Nhóm khóa học về cơ sở dữ liệu.', 1),
    (4, 'Công cụ phát triển', 'Nhóm khóa học về công cụ phát triển.', 1),
    (5, 'Dữ liệu và AI', 'Nhóm khóa học về dữ liệu và ai.', 1),
    (6, 'Thiết kế', 'Nhóm khóa học về thiết kế.', 1);

INSERT INTO Courses (course_id, title, description, learning_outcomes, price, image_url, instructor_id, category_id, status, created_at, updated_at) VALUES
    (1, 'Python cơ bản', 'Học Python 3 từ biến và kiểu dữ liệu đến chương trình dòng lệnh. Dùng một đơn hàng nhỏ để hiểu điều kiện, vòng lặp, cách tách hàm và xử lý lỗi khi đọc tệp. Cuối khóa, bạn có thể tính tổng tiền và kiểm tra dữ liệu đầu vào.', JSON_ARRAY('Biến và kiểu dữ liệu', 'Điều kiện và vòng lặp', 'Hàm và giá trị trả về', 'Đọc tệp và xử lý lỗi'), 199000, '/api/images/course-01.jpg', 2, 1, 'Published', @seed_time, @seed_time),
    (2, 'Java cơ bản', 'Bắt đầu với JDK và chương trình Main.java. Học kiểu nguyên thủy, mảng, lớp và ArrayList qua bài toán quản lý sách. Cuối khóa, chương trình có thể đọc số và báo lỗi nhập liệu mà vẫn tiếp tục chạy.', JSON_ARRAY('Kiểu dữ liệu và chương trình Java', 'Điều kiện và mảng', 'Lớp và đóng gói', 'Danh sách và ngoại lệ'), 229000, '/api/images/course-02.jpg', 2, 1, 'Published', @seed_time, @seed_time),
    (3, 'HTML và CSS', 'Tạo một trang giới thiệu tiếng Việt bằng HTML và CSS. Học thẻ ngữ nghĩa, nhãn biểu mẫu, Flexbox và cách kiểm tra giao diện thích ứng. Sản phẩm cuối là một trang chạy trong trình duyệt ở cả màn hình nhỏ và lớn.', JSON_ARRAY('Cấu trúc tài liệu HTML', 'Biểu mẫu có nhãn', 'Hộp CSS và Flexbox', 'Trang responsive'), 179000, '/api/images/course-03.jpg', 2, 2, 'Published', @seed_time, @seed_time),
    (4, 'JavaScript', 'Dùng JavaScript để xử lý giá, lọc danh sách sản phẩm, cập nhật DOM và lấy JSON. Qua bốn bài, bạn sẽ làm một giao diện nhỏ có tương tác và xử lý trạng thái tải dữ liệu.', JSON_ARRAY('Biến và hàm', 'Mảng và đối tượng', 'DOM và sự kiện', 'Gọi API bất đồng bộ'), 219000, '/api/images/course-04.jpg', 2, 2, 'Published', @seed_time, @seed_time),
    (5, 'MySQL thực hành', 'Dùng MySQL để tra cứu và tổng hợp đơn hàng trên DB học tập. Bắt đầu bằng lọc, sắp xếp, rồi nối bảng, tính doanh thu và kiểm tra giao dịch với chỉ mục.', JSON_ARRAY('Lọc và sắp xếp bản ghi', 'Nối bảng bằng JOIN', 'Thống kê theo nhóm', 'Giao dịch và chỉ mục'), 239000, '/api/images/course-05.jpg', 2, 3, 'Published', @seed_time, @seed_time),
    (6, 'Thiết kế cơ sở dữ liệu', 'Thiết kế DB cho bài toán bán hàng. Xác định thực thể, khóa chính, quan hệ nhiều–nhiều, ràng buộc và chuẩn hóa. Kết quả là sơ đồ có thể triển khai bằng các bảng liên kết.', JSON_ARRAY('Thực thể và khóa chính', 'Quan hệ và khóa ngoại', 'Chuẩn hóa dữ liệu', 'Ràng buộc dữ liệu'), 249000, '/api/images/course-06.jpg', 2, 3, 'Published', @seed_time, @seed_time),
    (7, 'Git và GitHub', 'Luyện Git trong kho thực hành riêng. Học staging, commit, đọc lịch sử, tạo nhánh, xử lý merge và trình bày thay đổi bằng pull request.', JSON_ARRAY('Kho mã và vùng staging', 'Commit và đọc lịch sử', 'Nhánh và merge', 'Pull request và review'), 169000, '/api/images/course-07.jpg', 2, 4, 'Published', @seed_time, @seed_time),
    (8, 'React cơ bản', 'Xây danh mục khóa học bằng React. Bắt đầu bằng component, JSX và props, sau đó dùng state để lọc danh sách và xử lý các trạng thái tải API.', JSON_ARRAY('Component và JSX', 'State và sự kiện', 'Danh sách và biểu mẫu', 'Tải dữ liệu và trạng thái'), 259000, '/api/images/course-08.jpg', 2, 2, 'Published', @seed_time, @seed_time),
    (9, 'AI nhập môn', 'Làm quen học máy qua bài toán giá nhà và thư rác. Học xác định đầu vào, nhãn, loại bài toán, cách chia dữ liệu và cách đọc precision, recall.', JSON_ARRAY('Đặc trưng và nhãn', 'Hồi quy và phân loại', 'Tập huấn luyện và kiểm tra', 'Đọc ma trận nhầm lẫn'), 269000, '/api/images/course-09.jpg', 2, 5, 'Published', @seed_time, @seed_time),
    (10, 'UI UX cơ bản', 'Thiết kế luồng đăng ký khóa học dựa trên nhu cầu học viên. Viết mục tiêu, vẽ luồng, phác thảo giao diện và quan sát người dùng hoàn thành một tác vụ.', JSON_ARRAY('Người dùng và mục tiêu', 'Luồng tác vụ', 'Wireframe và phân cấp', 'Kiểm thử khả dụng'), 189000, '/api/images/course-10.jpg', 2, 6, 'Published', @seed_time, @seed_time),
    (11, 'Python dữ liệu', 'Dùng Python để đọc, làm sạch và tổng hợp dữ liệu bán hàng. Tạo bảng doanh thu theo danh mục, vẽ biểu đồ theo tháng và diễn giải kết quả.', JSON_ARRAY('Đọc dữ liệu CSV', 'Làm sạch dữ liệu thiếu', 'Tổng hợp bằng pandas', 'Biểu đồ và diễn giải'), 279000, '/api/images/course-11.jpg', 2, 5, 'Published', @seed_time, @seed_time),
    (12, 'API REST', 'Thiết kế API danh mục khóa học. Đặt URL theo tài nguyên, chọn phương thức HTTP, kiểm tra JSON đầu vào và xây bộ ca kiểm thử phân trang.', JSON_ARRAY('Tài nguyên và URL', 'Phương thức và mã HTTP', 'JSON và kiểm tra đầu vào', 'Phân trang và kiểm thử API'), 249000, '/api/images/course-12.jpg', 2, 2, 'Published', @seed_time, @seed_time);

INSERT INTO Chapters (chapter_id, course_id, title, description, order_num, status, created_at, updated_at) VALUES
    (1, 1, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (2, 1, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (3, 2, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (4, 2, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (5, 3, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (6, 3, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (7, 4, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (8, 4, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (9, 5, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (10, 5, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (11, 6, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (12, 6, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (13, 7, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (14, 7, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (15, 8, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (16, 8, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (17, 9, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (18, 9, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (19, 10, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (20, 10, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (21, 11, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (22, 11, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time),
    (23, 12, 'Nền tảng', 'Xem lộ trình và làm quen với hai chủ đề đầu tiên.', 1, 'Active', @seed_time, @seed_time),
    (24, 12, 'Thực hành', 'Áp dụng kiến thức qua hai bài tập thực hành.', 2, 'Active', @seed_time, @seed_time);

INSERT INTO Lessons (lesson_id, chapter_id, title, order_num, status, created_at, updated_at) VALUES
    (1, 1, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (2, 1, 'Biến và kiểu dữ liệu', 2, 'Active', @seed_time, @seed_time),
    (3, 1, 'Điều kiện và vòng lặp', 3, 'Active', @seed_time, @seed_time),
    (4, 2, 'Hàm và giá trị trả về', 1, 'Active', @seed_time, @seed_time),
    (5, 2, 'Đọc tệp và xử lý lỗi', 2, 'Active', @seed_time, @seed_time),
    (6, 3, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (7, 3, 'Kiểu dữ liệu và chương trình Java', 2, 'Active', @seed_time, @seed_time),
    (8, 3, 'Điều kiện và mảng', 3, 'Active', @seed_time, @seed_time),
    (9, 4, 'Lớp và đóng gói', 1, 'Active', @seed_time, @seed_time),
    (10, 4, 'Danh sách và ngoại lệ', 2, 'Active', @seed_time, @seed_time),
    (11, 5, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (12, 5, 'Cấu trúc tài liệu HTML', 2, 'Active', @seed_time, @seed_time),
    (13, 5, 'Biểu mẫu có nhãn', 3, 'Active', @seed_time, @seed_time),
    (14, 6, 'Hộp CSS và Flexbox', 1, 'Active', @seed_time, @seed_time),
    (15, 6, 'Trang responsive', 2, 'Active', @seed_time, @seed_time),
    (16, 7, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (17, 7, 'Biến và hàm', 2, 'Active', @seed_time, @seed_time),
    (18, 7, 'Mảng và đối tượng', 3, 'Active', @seed_time, @seed_time),
    (19, 8, 'DOM và sự kiện', 1, 'Active', @seed_time, @seed_time),
    (20, 8, 'Gọi API bất đồng bộ', 2, 'Active', @seed_time, @seed_time),
    (21, 9, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (22, 9, 'Lọc và sắp xếp bản ghi', 2, 'Active', @seed_time, @seed_time),
    (23, 9, 'Nối bảng bằng JOIN', 3, 'Active', @seed_time, @seed_time),
    (24, 10, 'Thống kê theo nhóm', 1, 'Active', @seed_time, @seed_time),
    (25, 10, 'Giao dịch và chỉ mục', 2, 'Active', @seed_time, @seed_time),
    (26, 11, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (27, 11, 'Thực thể và khóa chính', 2, 'Active', @seed_time, @seed_time),
    (28, 11, 'Quan hệ và khóa ngoại', 3, 'Active', @seed_time, @seed_time),
    (29, 12, 'Chuẩn hóa dữ liệu', 1, 'Active', @seed_time, @seed_time),
    (30, 12, 'Ràng buộc dữ liệu', 2, 'Active', @seed_time, @seed_time),
    (31, 13, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (32, 13, 'Kho mã và vùng staging', 2, 'Active', @seed_time, @seed_time),
    (33, 13, 'Commit và đọc lịch sử', 3, 'Active', @seed_time, @seed_time),
    (34, 14, 'Nhánh và merge', 1, 'Active', @seed_time, @seed_time),
    (35, 14, 'Pull request và review', 2, 'Active', @seed_time, @seed_time),
    (36, 15, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (37, 15, 'Component và JSX', 2, 'Active', @seed_time, @seed_time),
    (38, 15, 'State và sự kiện', 3, 'Active', @seed_time, @seed_time),
    (39, 16, 'Danh sách và biểu mẫu', 1, 'Active', @seed_time, @seed_time),
    (40, 16, 'Tải dữ liệu và trạng thái', 2, 'Active', @seed_time, @seed_time),
    (41, 17, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (42, 17, 'Đặc trưng và nhãn', 2, 'Active', @seed_time, @seed_time),
    (43, 17, 'Hồi quy và phân loại', 3, 'Active', @seed_time, @seed_time),
    (44, 18, 'Tập huấn luyện và kiểm tra', 1, 'Active', @seed_time, @seed_time),
    (45, 18, 'Đọc ma trận nhầm lẫn', 2, 'Active', @seed_time, @seed_time),
    (46, 19, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (47, 19, 'Người dùng và mục tiêu', 2, 'Active', @seed_time, @seed_time),
    (48, 19, 'Luồng tác vụ', 3, 'Active', @seed_time, @seed_time),
    (49, 20, 'Wireframe và phân cấp', 1, 'Active', @seed_time, @seed_time),
    (50, 20, 'Kiểm thử khả dụng', 2, 'Active', @seed_time, @seed_time),
    (51, 21, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (52, 21, 'Đọc dữ liệu CSV', 2, 'Active', @seed_time, @seed_time),
    (53, 21, 'Làm sạch dữ liệu thiếu', 3, 'Active', @seed_time, @seed_time),
    (54, 22, 'Tổng hợp bằng pandas', 1, 'Active', @seed_time, @seed_time),
    (55, 22, 'Biểu đồ và diễn giải', 2, 'Active', @seed_time, @seed_time),
    (56, 23, 'Video giới thiệu khóa học', 1, 'Active', @seed_time, @seed_time),
    (57, 23, 'Tài nguyên và URL', 2, 'Active', @seed_time, @seed_time),
    (58, 23, 'Phương thức và mã HTTP', 3, 'Active', @seed_time, @seed_time),
    (59, 24, 'JSON và kiểm tra đầu vào', 1, 'Active', @seed_time, @seed_time),
    (60, 24, 'Phân trang và kiểm thử API', 2, 'Active', @seed_time, @seed_time);

INSERT INTO LessonContents (lesson_id, title, content_type, content_data, order_num, status, created_at, updated_at) VALUES
    (1, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-01.mp4', 1, 'Active', @seed_time, @seed_time),
    (1, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/01-01-01-python-co-ban-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (2, 'Biến và kiểu dữ liệu', 'Text', 'Mục tiêu và thực hành
Gán số lượng bằng 3 và đơn giá bằng 25000. In tên sản phẩm và tổng tiền bằng f-string. Kết quả cần là 75000 đ. Đổi số lượng thành 0 để kiểm tra trường hợp biên.', 1, 'Active', @seed_time, @seed_time),
    (2, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-01.mp4', 2, 'Active', @seed_time, @seed_time),
    (2, 'Tài liệu PDF: Biến và kiểu dữ liệu', 'PDF', '/api/lesson-content/files/01-01-02-python-co-ban-bien-va-kieu-du-lieu.pdf', 3, 'Active', @seed_time, @seed_time),
    (3, 'Điều kiện và vòng lặp', 'Text', 'Mục tiêu và thực hành
Duyệt danh sách điểm [35, 80, 65]. Đếm số điểm từ 60 trở lên; kết quả là 2. Thử thêm danh sách rỗng, kết quả là 0.', 1, 'Active', @seed_time, @seed_time),
    (3, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-01.mp4', 2, 'Active', @seed_time, @seed_time),
    (3, 'Tài liệu PDF: Điều kiện và vòng lặp', 'PDF', '/api/lesson-content/files/01-01-03-python-co-ban-dieu-kien-va-vong-lap.pdf', 3, 'Active', @seed_time, @seed_time),
    (4, 'Hàm và giá trị trả về', 'Text', 'Mục tiêu và thực hành
Viết hàm tong_tien(so_luong, don_gia) trả về tích. Kiểm tra tong_tien(2, 45000) bằng 90000 rồi cộng một đơn thứ hai.', 1, 'Active', @seed_time, @seed_time),
    (4, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-01.mp4', 2, 'Active', @seed_time, @seed_time),
    (4, 'Tài liệu PDF: Hàm và giá trị trả về', 'PDF', '/api/lesson-content/files/01-02-01-python-co-ban-ham-va-gia-tri-tra-ve.pdf', 3, 'Active', @seed_time, @seed_time),
    (5, 'Đọc tệp và xử lý lỗi', 'Text', 'Mục tiêu và thực hành
Đọc don-hang.txt bằng with open và UTF-8. Bỏ qua dòng trống khi đếm. Đổi tên tệp để thử bắt FileNotFoundError.', 1, 'Active', @seed_time, @seed_time),
    (5, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-01.mp4', 2, 'Active', @seed_time, @seed_time),
    (5, 'Tài liệu PDF: Đọc tệp và xử lý lỗi', 'PDF', '/api/lesson-content/files/01-02-02-python-co-ban-doc-tep-va-xu-ly-loi.pdf', 3, 'Active', @seed_time, @seed_time),
    (6, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-02.mp4', 1, 'Active', @seed_time, @seed_time),
    (6, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/02-01-01-java-co-ban-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (7, 'Kiểu dữ liệu và chương trình Java', 'Text', 'Mục tiêu và thực hành
Khai báo int quantity = 3 trong hàm main và in quantity * 25000. Biên dịch bằng javac Main.java rồi chạy java Main; kết quả 75000.', 1, 'Active', @seed_time, @seed_time),
    (7, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-02.mp4', 2, 'Active', @seed_time, @seed_time),
    (7, 'Tài liệu PDF: Kiểu dữ liệu và chương trình Java', 'PDF', '/api/lesson-content/files/02-01-02-java-co-ban-kieu-du-lieu-va-chuong-trinh-java.pdf', 3, 'Active', @seed_time, @seed_time),
    (8, 'Điều kiện và mảng', 'Text', 'Mục tiêu và thực hành
Duyệt int[] scores = {35, 80, 65} bằng for-each để tìm 80. Với mảng toàn số âm, lấy phần tử đầu làm giá trị lớn nhất ban đầu.', 1, 'Active', @seed_time, @seed_time),
    (8, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-02.mp4', 2, 'Active', @seed_time, @seed_time),
    (8, 'Tài liệu PDF: Điều kiện và mảng', 'PDF', '/api/lesson-content/files/02-01-03-java-co-ban-dieu-kien-va-mang.pdf', 3, 'Active', @seed_time, @seed_time),
    (9, 'Lớp và đóng gói', 'Text', 'Mục tiêu và thực hành
Tạo Book với private final String title, constructor và getTitle(). Tạo hai đối tượng và in đúng tiêu đề của từng đối tượng.', 1, 'Active', @seed_time, @seed_time),
    (9, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-02.mp4', 2, 'Active', @seed_time, @seed_time),
    (9, 'Tài liệu PDF: Lớp và đóng gói', 'PDF', '/api/lesson-content/files/02-02-01-java-co-ban-lop-va-dong-goi.pdf', 3, 'Active', @seed_time, @seed_time),
    (10, 'Danh sách và ngoại lệ', 'Text', 'Mục tiêu và thực hành
Đưa Book vào ArrayList. Dùng Integer.parseInt cho 12 và abc, xử lý NumberFormatException để chương trình không bị dừng.', 1, 'Active', @seed_time, @seed_time),
    (10, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-02.mp4', 2, 'Active', @seed_time, @seed_time),
    (10, 'Tài liệu PDF: Danh sách và ngoại lệ', 'PDF', '/api/lesson-content/files/02-02-02-java-co-ban-danh-sach-va-ngoai-le.pdf', 3, 'Active', @seed_time, @seed_time),
    (11, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-03.mp4', 1, 'Active', @seed_time, @seed_time),
    (11, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/03-01-01-html-va-css-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (12, 'Cấu trúc tài liệu HTML', 'Text', 'Mục tiêu và thực hành
Tạo index.html với doctype, lang=vi, meta charset=utf-8, title, main và h1. Kiểm tra tên tab và dấu tiếng Việt khi mở trong trình duyệt.', 1, 'Active', @seed_time, @seed_time),
    (12, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-03.mp4', 2, 'Active', @seed_time, @seed_time),
    (12, 'Tài liệu PDF: Cấu trúc tài liệu HTML', 'PDF', '/api/lesson-content/files/03-01-02-html-va-css-cau-truc-tai-lieu-html.pdf', 3, 'Active', @seed_time, @seed_time),
    (13, 'Biểu mẫu có nhãn', 'Text', 'Mục tiêu và thực hành
Liên kết label for=email với input id=email. Dùng type=email và required; thử để trống, nhập abc, rồi nhập an@example.com.', 1, 'Active', @seed_time, @seed_time),
    (13, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-03.mp4', 2, 'Active', @seed_time, @seed_time),
    (13, 'Tài liệu PDF: Biểu mẫu có nhãn', 'PDF', '/api/lesson-content/files/03-01-03-html-va-css-bieu-mau-co-nhan.pdf', 3, 'Active', @seed_time, @seed_time),
    (14, 'Hộp CSS và Flexbox', 'Text', 'Mục tiêu và thực hành
Đặt display:flex, flex-wrap:wrap và gap:16px cho phần tử cha. Thu hẹp cửa sổ để kiểm tra ba thẻ con tự xuống dòng.', 1, 'Active', @seed_time, @seed_time),
    (14, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-03.mp4', 2, 'Active', @seed_time, @seed_time),
    (14, 'Tài liệu PDF: Hộp CSS và Flexbox', 'PDF', '/api/lesson-content/files/03-02-01-html-va-css-hop-css-va-flexbox.pdf', 3, 'Active', @seed_time, @seed_time),
    (15, 'Trang responsive', 'Text', 'Mục tiêu và thực hành
Dùng DevTools kiểm tra ở 375 px và 1024 px. Viết media query cho màn hình nhỏ và kiểm tra không có cuộn ngang.', 1, 'Active', @seed_time, @seed_time),
    (15, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-03.mp4', 2, 'Active', @seed_time, @seed_time),
    (15, 'Tài liệu PDF: Trang responsive', 'PDF', '/api/lesson-content/files/03-02-02-html-va-css-trang-responsive.pdf', 3, 'Active', @seed_time, @seed_time),
    (16, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-04.mp4', 1, 'Active', @seed_time, @seed_time),
    (16, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/04-01-01-javascript-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (17, 'Biến và hàm', 'Text', 'Mục tiêu và thực hành
Dùng const lưu tỷ lệ giảm giá và viết hàm trả về giá sau khi giảm 10%. Thử 100000 được 90000 và đầu vào 0 được 0.', 1, 'Active', @seed_time, @seed_time),
    (17, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-04.mp4', 2, 'Active', @seed_time, @seed_time),
    (17, 'Tài liệu PDF: Biến và hàm', 'PDF', '/api/lesson-content/files/04-01-02-javascript-bien-va-ham.pdf', 3, 'Active', @seed_time, @seed_time),
    (18, 'Mảng và đối tượng', 'Text', 'Mục tiêu và thực hành
Cho ba sản phẩm giá 50000, 100000 và 150000. Dùng filter với price < 100000 rồi map lấy tên; chỉ còn sản phẩm 50000.', 1, 'Active', @seed_time, @seed_time),
    (18, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-04.mp4', 2, 'Active', @seed_time, @seed_time),
    (18, 'Tài liệu PDF: Mảng và đối tượng', 'PDF', '/api/lesson-content/files/04-01-03-javascript-mang-va-doi-tuong.pdf', 3, 'Active', @seed_time, @seed_time),
    (19, 'DOM và sự kiện', 'Text', 'Mục tiêu và thực hành
Tạo nút và span hiển thị 0; dùng addEventListener cập nhật textContent. Bấm ba lần phải thấy 3.', 1, 'Active', @seed_time, @seed_time),
    (19, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-04.mp4', 2, 'Active', @seed_time, @seed_time),
    (19, 'Tài liệu PDF: DOM và sự kiện', 'PDF', '/api/lesson-content/files/04-02-01-javascript-dom-va-su-kien.pdf', 3, 'Active', @seed_time, @seed_time),
    (20, 'Gọi API bất đồng bộ', 'Text', 'Mục tiêu và thực hành
Dùng fetch với một file JSON qua máy chủ phát triển. Kiểm tra response.ok trước khi đọc JSON; thử đường dẫn thiếu để kiểm tra xử lý lỗi.', 1, 'Active', @seed_time, @seed_time),
    (20, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-04.mp4', 2, 'Active', @seed_time, @seed_time),
    (20, 'Tài liệu PDF: Gọi API bất đồng bộ', 'PDF', '/api/lesson-content/files/04-02-02-javascript-goi-api-bat-dong-bo.pdf', 3, 'Active', @seed_time, @seed_time),
    (21, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-05.mp4', 1, 'Active', @seed_time, @seed_time),
    (21, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/05-01-01-mysql-thuc-hanh-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (22, 'Lọc và sắp xếp bản ghi', 'Text', 'Mục tiêu và thực hành
Lọc ba đơn 70000, 100000 và 250000 bằng WHERE total_amount >= 100000. Sắp giảm dần để được 250000 rồi 100000.', 1, 'Active', @seed_time, @seed_time),
    (22, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-05.mp4', 2, 'Active', @seed_time, @seed_time),
    (22, 'Tài liệu PDF: Lọc và sắp xếp bản ghi', 'PDF', '/api/lesson-content/files/05-01-02-mysql-thuc-hanh-loc-va-sap-xep-ban-ghi.pdf', 3, 'Active', @seed_time, @seed_time),
    (23, 'Nối bảng bằng JOIN', 'Text', 'Mục tiêu và thực hành
Tạo khách A có hai đơn và B chưa có đơn. INNER JOIN trả hai dòng của A; LEFT JOIN thêm B với dữ liệu đơn là NULL.', 1, 'Active', @seed_time, @seed_time),
    (23, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-05.mp4', 2, 'Active', @seed_time, @seed_time),
    (23, 'Tài liệu PDF: Nối bảng bằng JOIN', 'PDF', '/api/lesson-content/files/05-01-03-mysql-thuc-hanh-noi-bang-bang-join.pdf', 3, 'Active', @seed_time, @seed_time),
    (24, 'Thống kê theo nhóm', 'Text', 'Mục tiêu và thực hành
A có đơn 100000 và 150000, B có 50000. GROUP BY khách hàng, SUM số tiền và HAVING COUNT(*) >= 2. Kết quả là A với 250000.', 1, 'Active', @seed_time, @seed_time),
    (24, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-05.mp4', 2, 'Active', @seed_time, @seed_time),
    (24, 'Tài liệu PDF: Thống kê theo nhóm', 'PDF', '/api/lesson-content/files/05-02-01-mysql-thuc-hanh-thong-ke-theo-nhom.pdf', 3, 'Active', @seed_time, @seed_time),
    (25, 'Giao dịch và chỉ mục', 'Text', 'Mục tiêu và thực hành
Dùng START TRANSACTION và ROLLBACK để thử một UPDATE trên bảng mẫu. Dùng EXPLAIN và đọc cột key để xem chỉ mục được chọn.', 1, 'Active', @seed_time, @seed_time),
    (25, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-05.mp4', 2, 'Active', @seed_time, @seed_time),
    (25, 'Tài liệu PDF: Giao dịch và chỉ mục', 'PDF', '/api/lesson-content/files/05-02-02-mysql-thuc-hanh-giao-dich-va-chi-muc.pdf', 3, 'Active', @seed_time, @seed_time),
    (26, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-06.mp4', 1, 'Active', @seed_time, @seed_time),
    (26, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/06-01-01-thiet-ke-co-so-du-lieu-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (27, 'Thực thể và khóa chính', 'Text', 'Mục tiêu và thực hành
Liệt kê khách hàng, đơn hàng và sản phẩm. Gán ID làm khóa chính để cho phép hai khách hàng trùng tên.', 1, 'Active', @seed_time, @seed_time),
    (27, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-06.mp4', 2, 'Active', @seed_time, @seed_time),
    (27, 'Tài liệu PDF: Thực thể và khóa chính', 'PDF', '/api/lesson-content/files/06-01-02-thiet-ke-co-so-du-lieu-thuc-the-va-khoa-chinh.pdf', 3, 'Active', @seed_time, @seed_time),
    (28, 'Quan hệ và khóa ngoại', 'Text', 'Mục tiêu và thực hành
Tạo bảng chi tiết gồm order_id, product_id, quantity và unit_price. Lưu đơn giá lúc mua để thay đổi giá hiện tại không ảnh hưởng đơn cũ.', 1, 'Active', @seed_time, @seed_time),
    (28, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-06.mp4', 2, 'Active', @seed_time, @seed_time),
    (28, 'Tài liệu PDF: Quan hệ và khóa ngoại', 'PDF', '/api/lesson-content/files/06-01-03-thiet-ke-co-so-du-lieu-quan-he-va-khoa-ngoai.pdf', 3, 'Active', @seed_time, @seed_time),
    (29, 'Chuẩn hóa dữ liệu', 'Text', 'Mục tiêu và thực hành
Tách thông tin khách hàng khỏi bảng đơn rồi dùng JOIN. Thử đổi tên khách ở một nơi và kiểm tra cả hai đơn lấy cùng tên mới.', 1, 'Active', @seed_time, @seed_time),
    (29, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-06.mp4', 2, 'Active', @seed_time, @seed_time),
    (29, 'Tài liệu PDF: Chuẩn hóa dữ liệu', 'PDF', '/api/lesson-content/files/06-02-01-thiet-ke-co-so-du-lieu-chuan-hoa-du-lieu.pdf', 3, 'Active', @seed_time, @seed_time),
    (30, 'Ràng buộc dữ liệu', 'Text', 'Mục tiêu và thực hành
Thêm UNIQUE cho email, NOT NULL cho tên và khóa ngoại cho khách hàng của đơn. Thử email trùng và đơn tham chiếu ID không tồn tại.', 1, 'Active', @seed_time, @seed_time),
    (30, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-06.mp4', 2, 'Active', @seed_time, @seed_time),
    (30, 'Tài liệu PDF: Ràng buộc dữ liệu', 'PDF', '/api/lesson-content/files/06-02-02-thiet-ke-co-so-du-lieu-rang-buoc-du-lieu.pdf', 3, 'Active', @seed_time, @seed_time),
    (31, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-07.mp4', 1, 'Active', @seed_time, @seed_time),
    (31, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/07-01-01-git-va-github-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (32, 'Kho mã và vùng staging', 'Text', 'Mục tiêu và thực hành
Tạo kho với git init, thêm README, so sánh git status trước và sau git add. Dùng git diff --cached để xem phần sẽ commit.', 1, 'Active', @seed_time, @seed_time),
    (32, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-07.mp4', 2, 'Active', @seed_time, @seed_time),
    (32, 'Tài liệu PDF: Kho mã và vùng staging', 'PDF', '/api/lesson-content/files/07-01-02-git-va-github-kho-ma-va-vung-staging.pdf', 3, 'Active', @seed_time, @seed_time),
    (33, 'Commit và đọc lịch sử', 'Text', 'Mục tiêu và thực hành
Tạo hai commit nhỏ. Dùng git log --oneline và git show HEAD để phân biệt lịch sử với thay đổi mới nhất.', 1, 'Active', @seed_time, @seed_time),
    (33, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-07.mp4', 2, 'Active', @seed_time, @seed_time),
    (33, 'Tài liệu PDF: Commit và đọc lịch sử', 'PDF', '/api/lesson-content/files/07-01-03-git-va-github-commit-va-doc-lich-su.pdf', 3, 'Active', @seed_time, @seed_time),
    (34, 'Nhánh và merge', 'Text', 'Mục tiêu và thực hành
Sửa cùng một dòng trên hai nhánh trong kho thử. Merge, xử lý dấu xung đột rồi git add để hoàn thành.', 1, 'Active', @seed_time, @seed_time),
    (34, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-07.mp4', 2, 'Active', @seed_time, @seed_time),
    (34, 'Tài liệu PDF: Nhánh và merge', 'PDF', '/api/lesson-content/files/07-02-01-git-va-github-nhanh-va-merge.pdf', 3, 'Active', @seed_time, @seed_time),
    (35, 'Pull request và review', 'Text', 'Mục tiêu và thực hành
Tạo pull request trong kho thực hành. Ghi mục tiêu, cách kiểm tra và kết quả mong đợi để người khác có thể tái hiện.', 1, 'Active', @seed_time, @seed_time),
    (35, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-07.mp4', 2, 'Active', @seed_time, @seed_time),
    (35, 'Tài liệu PDF: Pull request và review', 'PDF', '/api/lesson-content/files/07-02-02-git-va-github-pull-request-va-review.pdf', 3, 'Active', @seed_time, @seed_time),
    (36, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-08.mp4', 1, 'Active', @seed_time, @seed_time),
    (36, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/08-01-01-react-co-ban-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (37, 'Component và JSX', 'Text', 'Mục tiêu và thực hành
Tạo CourseCard nhận title và price. Dùng hai bộ props để render hai thẻ có tên, giá riêng.', 1, 'Active', @seed_time, @seed_time),
    (37, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-08.mp4', 2, 'Active', @seed_time, @seed_time),
    (37, 'Tài liệu PDF: Component và JSX', 'PDF', '/api/lesson-content/files/08-01-02-react-co-ban-component-va-jsx.pdf', 3, 'Active', @seed_time, @seed_time),
    (38, 'State và sự kiện', 'Text', 'Mục tiêu và thực hành
Dùng useState(0) và setCount(prev => prev + 1). Sau ba lần bấm, giao diện phải hiện 3.', 1, 'Active', @seed_time, @seed_time),
    (38, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-08.mp4', 2, 'Active', @seed_time, @seed_time),
    (38, 'Tài liệu PDF: State và sự kiện', 'PDF', '/api/lesson-content/files/08-01-03-react-co-ban-state-va-su-kien.pdf', 3, 'Active', @seed_time, @seed_time),
    (39, 'Danh sách và biểu mẫu', 'Text', 'Mục tiêu và thực hành
Render danh sách với key là ID và ô nhập điều khiển bằng state. Nhập python để lọc, rồi xóa từ khóa để hiện tất cả.', 1, 'Active', @seed_time, @seed_time),
    (39, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-08.mp4', 2, 'Active', @seed_time, @seed_time),
    (39, 'Tài liệu PDF: Danh sách và biểu mẫu', 'PDF', '/api/lesson-content/files/08-02-01-react-co-ban-danh-sach-va-bieu-mau.pdf', 3, 'Active', @seed_time, @seed_time),
    (40, 'Tải dữ liệu và trạng thái', 'Text', 'Mục tiêu và thực hành
Gọi fetch khi component mở. Kiểm tra ba phản hồi: có dữ liệu, mảng rỗng và lỗi. Mỗi phản hồi cần hiển thị trạng thái tương ứng.', 1, 'Active', @seed_time, @seed_time),
    (40, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-08.mp4', 2, 'Active', @seed_time, @seed_time),
    (40, 'Tài liệu PDF: Tải dữ liệu và trạng thái', 'PDF', '/api/lesson-content/files/08-02-02-react-co-ban-tai-du-lieu-va-trang-thai.pdf', 3, 'Active', @seed_time, @seed_time),
    (41, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-09.mp4', 1, 'Active', @seed_time, @seed_time),
    (41, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/09-01-01-ai-nhap-mon-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (42, 'Đặc trưng và nhãn', 'Text', 'Mục tiêu và thực hành
Với bảng nhà có diện tích, số phòng và giá bán, dùng hai cột đầu làm đặc trưng và giữ giá bán làm nhãn.', 1, 'Active', @seed_time, @seed_time),
    (42, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-09.mp4', 2, 'Active', @seed_time, @seed_time),
    (42, 'Tài liệu PDF: Đặc trưng và nhãn', 'PDF', '/api/lesson-content/files/09-01-02-ai-nhap-mon-dac-trung-va-nhan.pdf', 3, 'Active', @seed_time, @seed_time),
    (43, 'Hồi quy và phân loại', 'Text', 'Mục tiêu và thực hành
So sánh dự đoán doanh thu với phát hiện thư rác. Bài đầu trả số liên tục, bài sau trả nhãn; chọn thước đo phù hợp.', 1, 'Active', @seed_time, @seed_time),
    (43, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-09.mp4', 2, 'Active', @seed_time, @seed_time),
    (43, 'Tài liệu PDF: Hồi quy và phân loại', 'PDF', '/api/lesson-content/files/09-01-03-ai-nhap-mon-hoi-quy-va-phan-loai.pdf', 3, 'Active', @seed_time, @seed_time),
    (44, 'Tập huấn luyện và kiểm tra', 'Text', 'Mục tiêu và thực hành
Chia 100 mẫu thành 80 huấn luyện và 20 kiểm tra. Chỉ học quy tắc tiền xử lý từ tập huấn luyện.', 1, 'Active', @seed_time, @seed_time),
    (44, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-09.mp4', 2, 'Active', @seed_time, @seed_time),
    (44, 'Tài liệu PDF: Tập huấn luyện và kiểm tra', 'PDF', '/api/lesson-content/files/09-02-01-ai-nhap-mon-tap-huan-luyen-va-kiem-tra.pdf', 3, 'Active', @seed_time, @seed_time),
    (45, 'Đọc ma trận nhầm lẫn', 'Text', 'Mục tiêu và thực hành
Với TP=8, FP=2 và FN=4, precision là 80% và recall khoảng 66,7%. Giải thích hai loại sai sót theo ví dụ thư rác.', 1, 'Active', @seed_time, @seed_time),
    (45, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-09.mp4', 2, 'Active', @seed_time, @seed_time),
    (45, 'Tài liệu PDF: Đọc ma trận nhầm lẫn', 'PDF', '/api/lesson-content/files/09-02-02-ai-nhap-mon-doc-ma-tran-nham-lan.pdf', 3, 'Active', @seed_time, @seed_time),
    (46, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-10.mp4', 1, 'Active', @seed_time, @seed_time),
    (46, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/10-01-01-ui-ux-co-ban-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (47, 'Người dùng và mục tiêu', 'Text', 'Mục tiêu và thực hành
Chọn một học viên mới có năm phút tìm khóa học. Liệt kê các tiêu chí họ cần xem, như chủ đề, giá và kỹ năng đầu ra.', 1, 'Active', @seed_time, @seed_time),
    (47, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-10.mp4', 2, 'Active', @seed_time, @seed_time),
    (47, 'Tài liệu PDF: Người dùng và mục tiêu', 'PDF', '/api/lesson-content/files/10-01-02-ui-ux-co-ban-nguoi-dung-va-muc-tieu.pdf', 3, 'Active', @seed_time, @seed_time),
    (48, 'Luồng tác vụ', 'Text', 'Mục tiêu và thực hành
Vẽ Danh mục → Chi tiết → Thanh toán → Kết quả. Thêm đường quay lại và bước thử lại khi thanh toán thất bại.', 1, 'Active', @seed_time, @seed_time),
    (48, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-10.mp4', 2, 'Active', @seed_time, @seed_time),
    (48, 'Tài liệu PDF: Luồng tác vụ', 'PDF', '/api/lesson-content/files/10-01-03-ui-ux-co-ban-luong-tac-vu.pdf', 3, 'Active', @seed_time, @seed_time),
    (49, 'Wireframe và phân cấp', 'Text', 'Mục tiêu và thực hành
Phác thảo tiêu đề, giá, mô tả và nút đăng ký. Nhờ người khác chỉ ra đâu là thông tin chính sau khi xem nhanh.', 1, 'Active', @seed_time, @seed_time),
    (49, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-10.mp4', 2, 'Active', @seed_time, @seed_time),
    (49, 'Tài liệu PDF: Wireframe và phân cấp', 'PDF', '/api/lesson-content/files/10-02-01-ui-ux-co-ban-wireframe-va-phan-cap.pdf', 3, 'Active', @seed_time, @seed_time),
    (50, 'Kiểm thử khả dụng', 'Text', 'Mục tiêu và thực hành
Giao tác vụ tìm khóa dưới 200000 đ. Ghi chỗ người thử dừng hoặc bấm nhầm, sửa một điểm rồi kiểm tra lại.', 1, 'Active', @seed_time, @seed_time),
    (50, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-10.mp4', 2, 'Active', @seed_time, @seed_time),
    (50, 'Tài liệu PDF: Kiểm thử khả dụng', 'PDF', '/api/lesson-content/files/10-02-02-ui-ux-co-ban-kiem-thu-kha-dung.pdf', 3, 'Active', @seed_time, @seed_time),
    (51, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-11.mp4', 1, 'Active', @seed_time, @seed_time),
    (51, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/11-01-01-python-du-lieu-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (52, 'Đọc dữ liệu CSV', 'Text', 'Mục tiêu và thực hành
Tạo CSV UTF-8 gồm san_pham,so_luong,don_gia. Dùng csv.DictReader đọc hai dòng và chuyển số lượng, đơn giá sang int trước khi nhân.', 1, 'Active', @seed_time, @seed_time),
    (52, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-11.mp4', 2, 'Active', @seed_time, @seed_time),
    (52, 'Tài liệu PDF: Đọc dữ liệu CSV', 'PDF', '/api/lesson-content/files/11-01-02-python-du-lieu-doc-du-lieu-csv.pdf', 3, 'Active', @seed_time, @seed_time),
    (53, 'Làm sạch dữ liệu thiếu', 'Text', 'Mục tiêu và thực hành
Chuẩn hóa tên bằng strip và đánh dấu dòng thiếu số lượng. Báo rõ tổng số dòng bị loại khỏi phép tính.', 1, 'Active', @seed_time, @seed_time),
    (53, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-11.mp4', 2, 'Active', @seed_time, @seed_time),
    (53, 'Tài liệu PDF: Làm sạch dữ liệu thiếu', 'PDF', '/api/lesson-content/files/11-01-03-python-du-lieu-lam-sach-du-lieu-thieu.pdf', 3, 'Active', @seed_time, @seed_time),
    (54, 'Tổng hợp bằng pandas', 'Text', 'Mục tiêu và thực hành
Tính cột doanh_thu, rồi groupby theo danh_muc và sum. Đối chiếu tổng theo nhóm với doanh thu chung.', 1, 'Active', @seed_time, @seed_time),
    (54, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-11.mp4', 2, 'Active', @seed_time, @seed_time),
    (54, 'Tài liệu PDF: Tổng hợp bằng pandas', 'PDF', '/api/lesson-content/files/11-02-01-python-du-lieu-tong-hop-bang-pandas.pdf', 3, 'Active', @seed_time, @seed_time),
    (55, 'Biểu đồ và diễn giải', 'Text', 'Mục tiêu và thực hành
Vẽ biểu đồ cột theo tháng và ghi đơn vị VND. Từ 200000 lên 300000 là tăng 100000, tương đương 50%.', 1, 'Active', @seed_time, @seed_time),
    (55, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-11.mp4', 2, 'Active', @seed_time, @seed_time),
    (55, 'Tài liệu PDF: Biểu đồ và diễn giải', 'PDF', '/api/lesson-content/files/11-02-02-python-du-lieu-bieu-do-va-dien-giai.pdf', 3, 'Active', @seed_time, @seed_time),
    (56, 'Video giới thiệu khóa học', 'Video', '/api/videos/stream/intro-12.mp4', 1, 'Active', @seed_time, @seed_time),
    (56, 'Tài liệu PDF: Video giới thiệu khóa học', 'PDF', '/api/lesson-content/files/12-01-01-api-rest-video-gioi-thieu-khoa-hoc.pdf', 2, 'Active', @seed_time, @seed_time),
    (57, 'Tài nguyên và URL', 'Text', 'Mục tiêu và thực hành
Dùng GET /api/courses cho danh sách và GET /api/courses/7 cho một khóa. Trả 404 khi ID không tồn tại.', 1, 'Active', @seed_time, @seed_time),
    (57, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-12.mp4', 2, 'Active', @seed_time, @seed_time),
    (57, 'Tài liệu PDF: Tài nguyên và URL', 'PDF', '/api/lesson-content/files/12-01-02-api-rest-tai-nguyen-va-url.pdf', 3, 'Active', @seed_time, @seed_time),
    (58, 'Phương thức và mã HTTP', 'Text', 'Mục tiêu và thực hành
Đối chiếu GET thành công với 200, POST tạo mới với 201, tài nguyên thiếu với 404 và JSON không hợp lệ với 400.', 1, 'Active', @seed_time, @seed_time),
    (58, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-12.mp4', 2, 'Active', @seed_time, @seed_time),
    (58, 'Tài liệu PDF: Phương thức và mã HTTP', 'PDF', '/api/lesson-content/files/12-01-03-api-rest-phuong-thuc-va-ma-http.pdf', 3, 'Active', @seed_time, @seed_time),
    (59, 'JSON và kiểm tra đầu vào', 'Text', 'Mục tiêu và thực hành
Tạo JSON có title và price. Từ chối tiêu đề trống, giá âm và trả lỗi theo từng trường.', 1, 'Active', @seed_time, @seed_time),
    (59, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-12.mp4', 2, 'Active', @seed_time, @seed_time),
    (59, 'Tài liệu PDF: JSON và kiểm tra đầu vào', 'PDF', '/api/lesson-content/files/12-02-01-api-rest-json-va-kiem-tra-dau-vao.pdf', 3, 'Active', @seed_time, @seed_time),
    (60, 'Phân trang và kiểm thử API', 'Text', 'Mục tiêu và thực hành
Đặt page bắt đầu từ 0 và size từ 1 đến 100. Thử trang hợp lệ, trang vượt phạm vi và size=0; kiểm tra lần lượt dữ liệu, mảng rỗng và 400.', 1, 'Active', @seed_time, @seed_time),
    (60, 'Video giới thiệu khóa học (dùng chung)', 'Video', '/api/videos/stream/intro-12.mp4', 2, 'Active', @seed_time, @seed_time),
    (60, 'Tài liệu PDF: Phân trang và kiểm thử API', 'PDF', '/api/lesson-content/files/12-02-02-api-rest-phan-trang-va-kiem-thu-api.pdf', 3, 'Active', @seed_time, @seed_time);

-- 2.3. Đăng ký và giao dịch demo. Không khởi tạo giao dịch cổng thanh toán.
INSERT INTO CourseRegistrations (registration_id, enrollment_code, user_id, course_id, total_amount, status, created_at, updated_at) VALUES
    (1, 'EDU-DEMO-1-3', 3, 1, 199000, 'Paid', @seed_time, @seed_time),
    (2, 'EDU-DEMO-1-4', 4, 1, 199000, 'Pending', @seed_time, @seed_time),
    (3, 'EDU-DEMO-2-4', 4, 2, 229000, 'Paid', @seed_time, @seed_time),
    (4, 'EDU-DEMO-2-3', 3, 2, 229000, 'Pending', @seed_time, @seed_time),
    (5, 'EDU-DEMO-3-3', 3, 3, 179000, 'Paid', @seed_time, @seed_time),
    (6, 'EDU-DEMO-3-4', 4, 3, 179000, 'Failed', @seed_time, @seed_time),
    (7, 'EDU-DEMO-4-4', 4, 4, 219000, 'Paid', @seed_time, @seed_time),
    (8, 'EDU-DEMO-4-3', 3, 4, 219000, 'Pending', @seed_time, @seed_time),
    (9, 'EDU-DEMO-5-3', 3, 5, 239000, 'Paid', @seed_time, @seed_time),
    (10, 'EDU-DEMO-5-4', 4, 5, 239000, 'Pending', @seed_time, @seed_time),
    (11, 'EDU-DEMO-6-4', 4, 6, 249000, 'Paid', @seed_time, @seed_time),
    (12, 'EDU-DEMO-6-3', 3, 6, 249000, 'Failed', @seed_time, @seed_time),
    (13, 'EDU-DEMO-7-3', 3, 7, 169000, 'Paid', @seed_time, @seed_time),
    (14, 'EDU-DEMO-7-4', 4, 7, 169000, 'Pending', @seed_time, @seed_time),
    (15, 'EDU-DEMO-8-4', 4, 8, 259000, 'Paid', @seed_time, @seed_time),
    (16, 'EDU-DEMO-8-3', 3, 8, 259000, 'Pending', @seed_time, @seed_time),
    (17, 'EDU-DEMO-9-3', 3, 9, 269000, 'Paid', @seed_time, @seed_time),
    (18, 'EDU-DEMO-9-4', 4, 9, 269000, 'Failed', @seed_time, @seed_time),
    (19, 'EDU-DEMO-10-4', 4, 10, 189000, 'Paid', @seed_time, @seed_time),
    (20, 'EDU-DEMO-10-3', 3, 10, 189000, 'Pending', @seed_time, @seed_time),
    (21, 'EDU-DEMO-11-3', 3, 11, 279000, 'Paid', @seed_time, @seed_time),
    (22, 'EDU-DEMO-11-4', 4, 11, 279000, 'Pending', @seed_time, @seed_time),
    (23, 'EDU-DEMO-12-4', 4, 12, 249000, 'Paid', @seed_time, @seed_time),
    (24, 'EDU-DEMO-12-3', 3, 12, 249000, 'Failed', @seed_time, @seed_time);

INSERT INTO PaymentTransactions (registration_id, app_trans_id, order_id, payment_method, amount, status, created_at, updated_at) VALUES
    (1, 'EDU-DEMO-TX-1', 'EDU-DEMO-TX-1', 'ZaloPay', 199000, 'Success', @seed_time, @seed_time),
    (2, 'EDU-DEMO-TX-2', 'EDU-DEMO-TX-2', 'MoMo', 199000, 'Pending', @seed_time, @seed_time),
    (3, 'EDU-DEMO-TX-3', 'EDU-DEMO-TX-3', 'ZaloPay', 229000, 'Success', @seed_time, @seed_time),
    (4, 'EDU-DEMO-TX-4', 'EDU-DEMO-TX-4', 'MoMo', 229000, 'Pending', @seed_time, @seed_time),
    (5, 'EDU-DEMO-TX-5', 'EDU-DEMO-TX-5', 'ZaloPay', 179000, 'Success', @seed_time, @seed_time),
    (6, 'EDU-DEMO-TX-6', 'EDU-DEMO-TX-6', 'MoMo', 179000, 'Failed', @seed_time, @seed_time),
    (7, 'EDU-DEMO-TX-7', 'EDU-DEMO-TX-7', 'ZaloPay', 219000, 'Success', @seed_time, @seed_time),
    (8, 'EDU-DEMO-TX-8', 'EDU-DEMO-TX-8', 'MoMo', 219000, 'Pending', @seed_time, @seed_time),
    (9, 'EDU-DEMO-TX-9', 'EDU-DEMO-TX-9', 'ZaloPay', 239000, 'Success', @seed_time, @seed_time),
    (10, 'EDU-DEMO-TX-10', 'EDU-DEMO-TX-10', 'MoMo', 239000, 'Pending', @seed_time, @seed_time),
    (11, 'EDU-DEMO-TX-11', 'EDU-DEMO-TX-11', 'ZaloPay', 249000, 'Success', @seed_time, @seed_time),
    (12, 'EDU-DEMO-TX-12', 'EDU-DEMO-TX-12', 'MoMo', 249000, 'Failed', @seed_time, @seed_time),
    (13, 'EDU-DEMO-TX-13', 'EDU-DEMO-TX-13', 'ZaloPay', 169000, 'Success', @seed_time, @seed_time),
    (14, 'EDU-DEMO-TX-14', 'EDU-DEMO-TX-14', 'MoMo', 169000, 'Pending', @seed_time, @seed_time),
    (15, 'EDU-DEMO-TX-15', 'EDU-DEMO-TX-15', 'ZaloPay', 259000, 'Success', @seed_time, @seed_time),
    (16, 'EDU-DEMO-TX-16', 'EDU-DEMO-TX-16', 'MoMo', 259000, 'Pending', @seed_time, @seed_time),
    (17, 'EDU-DEMO-TX-17', 'EDU-DEMO-TX-17', 'ZaloPay', 269000, 'Success', @seed_time, @seed_time),
    (18, 'EDU-DEMO-TX-18', 'EDU-DEMO-TX-18', 'MoMo', 269000, 'Failed', @seed_time, @seed_time),
    (19, 'EDU-DEMO-TX-19', 'EDU-DEMO-TX-19', 'ZaloPay', 189000, 'Success', @seed_time, @seed_time),
    (20, 'EDU-DEMO-TX-20', 'EDU-DEMO-TX-20', 'MoMo', 189000, 'Pending', @seed_time, @seed_time),
    (21, 'EDU-DEMO-TX-21', 'EDU-DEMO-TX-21', 'ZaloPay', 279000, 'Success', @seed_time, @seed_time),
    (22, 'EDU-DEMO-TX-22', 'EDU-DEMO-TX-22', 'MoMo', 279000, 'Pending', @seed_time, @seed_time),
    (23, 'EDU-DEMO-TX-23', 'EDU-DEMO-TX-23', 'ZaloPay', 249000, 'Success', @seed_time, @seed_time),
    (24, 'EDU-DEMO-TX-24', 'EDU-DEMO-TX-24', 'MoMo', 249000, 'Failed', @seed_time, @seed_time);

-- 2.4. Bài kiểm tra và kết quả minh họa
INSERT INTO Quizzes (quiz_id, title, lesson_id, chapter_id, time_limit, passing_score, status, created_at, updated_at) VALUES
    (1, 'Kiểm tra nhanh: Python cơ bản', 4, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (2, 'Kiểm tra nhanh: Java cơ bản', 9, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (3, 'Kiểm tra nhanh: HTML và CSS', 14, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (4, 'Kiểm tra nhanh: JavaScript', 19, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (5, 'Kiểm tra nhanh: MySQL thực hành', 24, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (6, 'Kiểm tra nhanh: Thiết kế cơ sở dữ liệu', 29, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (7, 'Kiểm tra nhanh: Git và GitHub', 34, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (8, 'Kiểm tra nhanh: React cơ bản', 39, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (9, 'Kiểm tra nhanh: AI nhập môn', 44, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (10, 'Kiểm tra nhanh: UI UX cơ bản', 49, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (11, 'Kiểm tra nhanh: Python dữ liệu', 54, NULL, 5, NULL, 'Published', @seed_time, @seed_time),
    (12, 'Kiểm tra nhanh: API REST', 59, NULL, 5, NULL, 'Published', @seed_time, @seed_time);

INSERT INTO Questions (question_id, quiz_id, content, explanation, is_ai_generated, status, created_at, updated_at) VALUES
    (1, 1, 'Hàm nào hiển thị kết quả trong Python?', 'print() ghi giá trị ra đầu ra chuẩn.', 0, 'Published', @seed_time, @seed_time),
    (2, 2, 'Khai báo nào tạo biến số nguyên trong Java?', 'int biểu diễn một số nguyên.', 0, 'Published', @seed_time, @seed_time),
    (3, 3, 'Thuộc tính nào liên kết label với id của ô nhập?', 'Giá trị for phải trùng id của ô nhập tương ứng.', 0, 'Published', @seed_time, @seed_time),
    (4, 4, 'Phương thức mảng nào giữ các phần tử thỏa điều kiện?', 'filter() giữ phần tử khi hàm kiểm tra trả về giá trị đúng.', 0, 'Published', @seed_time, @seed_time),
    (5, 5, 'Mệnh đề nào lọc kết quả sau khi nhóm?', 'HAVING lọc các nhóm sau khi tổng hợp.', 0, 'Published', @seed_time, @seed_time),
    (6, 6, 'Khóa nào liên kết đơn hàng với khách hàng?', 'Khóa ngoại tham chiếu khóa của bảng được liên kết.', 0, 'Published', @seed_time, @seed_time),
    (7, 7, 'Lệnh nào xem trạng thái thư mục làm việc và staging?', 'git status liệt kê trạng thái tệp thay đổi và vùng staging.', 0, 'Published', @seed_time, @seed_time),
    (8, 8, 'Hook nào lưu bộ đếm cục bộ trong component?', 'useState lưu trạng thái và yêu cầu cập nhật giao diện khi giá trị thay đổi.', 0, 'Published', @seed_time, @seed_time),
    (9, 9, 'Tập nào dùng để đánh giá mô hình trên dữ liệu chưa thấy?', 'Tập kiểm tra được giữ riêng để đánh giá khả năng tổng quát hóa.', 0, 'Published', @seed_time, @seed_time),
    (10, 10, 'Cách nào kiểm tra người dùng có tìm được nút đăng ký?', 'Quan sát tác vụ thực tế giúp phát hiện điểm người dùng gặp khó khăn.', 0, 'Published', @seed_time, @seed_time),
    (11, 11, 'Phương thức pandas nào gom dữ liệu theo danh mục?', 'groupby() gom các dòng theo giá trị của một hoặc nhiều cột.', 0, 'Published', @seed_time, @seed_time),
    (12, 12, 'Mã HTTP nào thường dùng khi tạo tài nguyên thành công?', '201 Created cho biết yêu cầu đã tạo tài nguyên.', 0, 'Published', @seed_time, @seed_time);

INSERT INTO Answers (answer_id, question_id, content, is_correct) VALUES
    (1, 1, 'input()', 0),
    (2, 1, 'print()', 1),
    (3, 1, 'len()', 0),
    (4, 2, 'String quantity = 3;', 0),
    (5, 2, 'int quantity = 3;', 1),
    (6, 2, 'boolean quantity = 3;', 0),
    (7, 3, 'href', 0),
    (8, 3, 'for', 1),
    (9, 3, 'src', 0),
    (10, 4, 'map()', 0),
    (11, 4, 'filter()', 1),
    (12, 4, 'join()', 0),
    (13, 5, 'ORDER BY', 0),
    (14, 5, 'HAVING', 1),
    (15, 5, 'LIMIT', 0),
    (16, 6, 'Chỉ mục văn bản', 0),
    (17, 6, 'Khóa ngoại', 1),
    (18, 6, 'Giá trị mặc định', 0),
    (19, 7, 'git push', 0),
    (20, 7, 'git status', 1),
    (21, 7, 'git clone', 0),
    (22, 8, 'useEffect', 0),
    (23, 8, 'useState', 1),
    (24, 8, 'useRef', 0),
    (25, 9, 'Tập huấn luyện', 0),
    (26, 9, 'Tập kiểm tra', 1),
    (27, 9, 'Tập đã dùng để chỉnh mô hình', 0),
    (28, 10, 'Đếm số màu sử dụng', 0),
    (29, 10, 'Quan sát người dùng thực hiện tác vụ', 1),
    (30, 10, 'Kiểm tra độ dài tiêu đề', 0),
    (31, 11, 'head()', 0),
    (32, 11, 'groupby()', 1),
    (33, 11, 'dropna()', 0),
    (34, 12, '404', 0),
    (35, 12, '201', 1),
    (36, 12, '500', 0);

INSERT INTO QuizResults (result_id, quiz_id, student_id, attempt_number, score, status, created_at, submitted_at) VALUES
    (1, 1, 3, 1, 10, 'Pass', @seed_time, @seed_time),
    (2, 2, 4, 1, 10, 'Pass', @seed_time, @seed_time),
    (3, 3, 3, 1, 10, 'Pass', @seed_time, @seed_time),
    (4, 4, 4, 1, 0, 'Fail', @seed_time, @seed_time),
    (5, 5, 3, 1, 10, 'Pass', @seed_time, @seed_time),
    (6, 6, 4, 1, 10, 'Pass', @seed_time, @seed_time),
    (7, 7, 3, 1, 10, 'Pass', @seed_time, @seed_time),
    (8, 8, 4, 1, 0, 'Fail', @seed_time, @seed_time),
    (9, 9, 3, 1, 10, 'Pass', @seed_time, @seed_time),
    (10, 10, 4, 1, 10, 'Pass', @seed_time, @seed_time),
    (11, 11, 3, 1, 10, 'Pass', @seed_time, @seed_time),
    (12, 12, 4, 1, 0, 'Fail', @seed_time, @seed_time);

INSERT INTO StudentAnswers (result_id, question_id, selected_answer_id, is_correct) VALUES
    (1, 1, 2, 1),
    (2, 2, 5, 1),
    (3, 3, 8, 1),
    (4, 4, 10, 0),
    (5, 5, 14, 1),
    (6, 6, 17, 1),
    (7, 7, 20, 1),
    (8, 8, 22, 0),
    (9, 9, 26, 1),
    (10, 10, 29, 1),
    (11, 11, 32, 1),
    (12, 12, 34, 0);

INSERT INTO AIChatHistories (result_id, lesson_id, message_role, message_content, created_at) VALUES
    (1, 4, 'User', 'Giải thích giúp mình: Hàm nào hiển thị kết quả trong Python?', @seed_time),
    (1, 4, 'AI', 'print() ghi giá trị ra đầu ra chuẩn.', @seed_time),
    (2, 9, 'User', 'Giải thích giúp mình: Khai báo nào tạo biến số nguyên trong Java?', @seed_time),
    (2, 9, 'AI', 'int biểu diễn một số nguyên.', @seed_time),
    (3, 14, 'User', 'Giải thích giúp mình: Thuộc tính nào liên kết label với id của ô nhập?', @seed_time),
    (3, 14, 'AI', 'Giá trị for phải trùng id của ô nhập tương ứng.', @seed_time),
    (4, 19, 'User', 'Giải thích giúp mình: Phương thức mảng nào giữ các phần tử thỏa điều kiện?', @seed_time),
    (4, 19, 'AI', 'filter() giữ phần tử khi hàm kiểm tra trả về giá trị đúng.', @seed_time),
    (5, 24, 'User', 'Giải thích giúp mình: Mệnh đề nào lọc kết quả sau khi nhóm?', @seed_time),
    (5, 24, 'AI', 'HAVING lọc các nhóm sau khi tổng hợp.', @seed_time),
    (6, 29, 'User', 'Giải thích giúp mình: Khóa nào liên kết đơn hàng với khách hàng?', @seed_time),
    (6, 29, 'AI', 'Khóa ngoại tham chiếu khóa của bảng được liên kết.', @seed_time),
    (7, 34, 'User', 'Giải thích giúp mình: Lệnh nào xem trạng thái thư mục làm việc và staging?', @seed_time),
    (7, 34, 'AI', 'git status liệt kê trạng thái tệp thay đổi và vùng staging.', @seed_time),
    (8, 39, 'User', 'Giải thích giúp mình: Hook nào lưu bộ đếm cục bộ trong component?', @seed_time),
    (8, 39, 'AI', 'useState lưu trạng thái và yêu cầu cập nhật giao diện khi giá trị thay đổi.', @seed_time),
    (9, 44, 'User', 'Giải thích giúp mình: Tập nào dùng để đánh giá mô hình trên dữ liệu chưa thấy?', @seed_time),
    (9, 44, 'AI', 'Tập kiểm tra được giữ riêng để đánh giá khả năng tổng quát hóa.', @seed_time),
    (10, 49, 'User', 'Giải thích giúp mình: Cách nào kiểm tra người dùng có tìm được nút đăng ký?', @seed_time),
    (10, 49, 'AI', 'Quan sát tác vụ thực tế giúp phát hiện điểm người dùng gặp khó khăn.', @seed_time),
    (11, 54, 'User', 'Giải thích giúp mình: Phương thức pandas nào gom dữ liệu theo danh mục?', @seed_time),
    (11, 54, 'AI', 'groupby() gom các dòng theo giá trị của một hoặc nhiều cột.', @seed_time),
    (12, 59, 'User', 'Giải thích giúp mình: Mã HTTP nào thường dùng khi tạo tài nguyên thành công?', @seed_time),
    (12, 59, 'AI', '201 Created cho biết yêu cầu đã tạo tài nguyên.', @seed_time);

INSERT INTO Reviews (course_id, student_id, rating, comment, created_at, updated_at) VALUES
    (1, 3, 4, 'Video giới thiệu và bài tập trong khóa Python cơ bản giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (2, 4, 5, 'Video giới thiệu và bài tập trong khóa Java cơ bản giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (3, 3, 5, 'Video giới thiệu và bài tập trong khóa HTML và CSS giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (4, 4, 4, 'Video giới thiệu và bài tập trong khóa JavaScript giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (5, 3, 5, 'Video giới thiệu và bài tập trong khóa MySQL thực hành giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (6, 4, 5, 'Video giới thiệu và bài tập trong khóa Thiết kế cơ sở dữ liệu giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (7, 3, 4, 'Video giới thiệu và bài tập trong khóa Git và GitHub giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (8, 4, 5, 'Video giới thiệu và bài tập trong khóa React cơ bản giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (9, 3, 5, 'Video giới thiệu và bài tập trong khóa AI nhập môn giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (10, 4, 4, 'Video giới thiệu và bài tập trong khóa UI UX cơ bản giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (11, 3, 5, 'Video giới thiệu và bài tập trong khóa Python dữ liệu giúp mình dễ theo dõi.', @seed_time, @seed_time),
    (12, 4, 5, 'Video giới thiệu và bài tập trong khóa API REST giúp mình dễ theo dõi.', @seed_time, @seed_time);

COMMIT;

-- PHẦN 3. KIỂM TRA KẾT QUẢ
SELECT (SELECT COUNT(*) FROM Users) AS users,
       (SELECT COUNT(*) FROM Courses) AS courses,
       (SELECT COUNT(*) FROM Chapters) AS chapters,
       (SELECT COUNT(*) FROM Lessons) AS lessons,
       (SELECT COUNT(*) FROM LessonContents WHERE content_type = 'Video') AS videos,
       (SELECT COUNT(*) FROM LessonContents WHERE content_type = 'PDF') AS pdfs,
       (SELECT COUNT(*) FROM Quizzes) AS quizzes;
