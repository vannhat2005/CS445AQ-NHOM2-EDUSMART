# Cài dữ liệu EduSmart từ GitHub

`edusmart-setup.sql` cài một bộ dữ liệu demo dùng chung cho dự án. File dành cho MySQL 8.0 và schema mới hoặc rỗng.

## Cài bằng MySQL Workbench

1. Clone dự án và kết nối vào MySQL phát triển. Dùng một instance mới nếu máy đã có DB `edusmart_db` đang hoạt động.
2. Mở `database/edusmart-setup.sql` trong SQL Editor, bật dừng khi gặp lỗi rồi chạy toàn bộ file một lần. Lệnh tạo bảng không bỏ qua bảng đã tồn tại để tránh vô tình nạp thêm dữ liệu vào DB đang dùng.
3. Kiểm tra dòng kết quả cuối có 4 tài khoản, 12 khóa, 24 chương, 60 bài học, 60 mục video, 60 tài liệu PDF và 12 bài quiz.
4. Cấu hình tài khoản MySQL của máy qua `DB_USERNAME` và `DB_PASSWORD`. Chạy Spring Boot từ thư mục `back-end` để backend tìm đúng thư mục `uploads`. Khởi động frontend theo cấu hình dự án.

Tài khoản demo gồm `admin`, `instructor`, `student` và `student1`. Mật khẩu demo là `12345678`. Các tài khoản và giao dịch này dành riêng cho môi trường phát triển. Hai học viên được gán xen kẽ các khóa đã thanh toán để thử xem bài. Bản ghi giao dịch mẫu không tạo giao dịch với cổng thanh toán.

## Các file cần có trong commit

- `database/edusmart-setup.sql`
- `back-end/uploads/images/course-01.jpg` đến `course-12.jpg`
- `back-end/uploads/videos/intro-01.mp4` đến `intro-12.mp4`
- 60 PDF và `manifest.csv` trong `back-end/uploads/pdfs/`

MySQL lưu URL của media. Video giới thiệu của mỗi khóa được dùng chung cho các bài học thuộc khóa đó. Mỗi bài có một PDF riêng được đối chiếu qua manifest.

## Phạm vi dữ liệu

Bộ cài tái tạo dữ liệu mẫu từ schema, mã backend và các tệp có trong repo. Nội dung trong DB cục bộ có thể khác nếu đã chỉnh sửa bài học, thêm tài khoản hoặc phát sinh giao dịch sau khi nhập mẫu. Muốn đối chiếu nguyên trạng DB cục bộ, dùng **Server → Data Export** trong MySQL Workbench, chọn `edusmart_db`, chọn cấu trúc và dữ liệu rồi xuất vào tệp riêng. Rà soát tệp xuất trước khi chia sẻ để loại thông tin người dùng, token đang dùng và dữ liệu thanh toán thật. Lịch sử chat MongoDB, chỉ mục PDF và thiết lập dịch vụ AI nằm ngoài bộ cài MySQL.
