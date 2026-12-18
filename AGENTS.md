# AGENTS.md — Quy ước dự án LensHub Rental

Tài liệu này quy định các nguyên tắc kiến trúc, tiêu chuẩn mã nguồn, xử lý lỗi, bảo mật và quy trình kiểm chứng cho mọi agent làm việc trên dự án **LensHub Rental**.

---

## 1. Kiến trúc hệ thống

### 1.1 Backend (`backend/`)
- **Nền tảng:** Java 17, Spring Boot 3.3.x, Gradle, Spring Web, Spring Data JPA, MySQL Connector/J.
- **Phân tầng bắt buộc:**
  - `com.lenshub.controller`: Chỉ nhận request, đọc tham số/body, gọi Service và trả response HTTP. Không chứa logic nghiệp vụ.
  - `com.lenshub.service`: Chứa toàn bộ logic nghiệp vụ, validate nghiệp vụ, tính phí, kiểm tra trùng lịch và quản lý `@Transactional`.
  - `com.lenshub.repository`: Spring Data JPA interfaces truy vấn MySQL.
  - `com.lenshub.model`: JPA Entities (`Device`, `Rental`, `ExtensionLog`) và Enums (`DeviceCategory`, `RentalStatus`).
  - `com.lenshub.dto`: Request/Response DTOs (`CreateRentalRequest`, `ExtendRentalRequest`, `ReturnRentalRequest`, `ReturnReportResponse`, `ApiErrorResponse`).
  - `com.lenshub.exception`: `ApiException` và `GlobalExceptionHandler`.
  - `com.lenshub.config`: Cấu hình ứng dụng (`CorsConfig`).

### 1.2 Frontend (`frontend/`)
- **Nền tảng:** React 18 + Vite 5.
- **Cấu trúc:**
  - `src/api/rentalsApi.js`: Tập trung mọi lời gọi `fetch` tới `/api/...` (qua Vite proxy tới `http://localhost:8080`).
  - `src/App.jsx` (và các component con trong `src/components/` nếu tách): Giao diện quản lý danh sách đơn thuê, tạo đơn, nhận máy, gia hạn + lịch sử gia hạn, trả máy + quyết toán, báo cáo trả máy.
  - `src/styles.css`: Styling sạch, responsive, rõ ràng.

### 1.3 Database (`database/`)
- **Hệ quản trị:** MySQL 8 (`lenshub_db`).
- Hibernate cấu hình `spring.jpa.hibernate.ddl-auto=update` giúp tự tạo/cập nhật bảng mới (như `extension_logs`) mà vẫn tương thích hoàn toàn khi chạy lại `database/init.sql`.
- **Không sửa `database/init.sql`** làm hỏng dữ liệu mẫu hoặc khả năng reset database.

---

## 2. Quy tắc đặt tên

- **Java Class / Enum / Record:** `PascalCase` (VD: `RentalService`, `ExtensionLog`, `ReturnRentalRequest`).
- **Java Method / Variable / JSON field:** `camelCase` (VD: `extendRental`, `newEndDate`, `refundAmount`).
- **Java Constant:** `UPPER_SNAKE_CASE` (VD: `MAX_RENTAL_DAYS`, `MAX_EXTENSION_COUNT`).
- **Database Table / Column:** `snake_case` (VD: `extension_logs`, `rental_id`, `old_end_date`, `created_at`).
- **REST API Endpoints:** Danh từ số nhiều, chữ thường, dùng động từ cho action chuyển trạng thái:
  - `GET /api/health`
  - `GET /api/devices`
  - `GET /api/rentals` (query: `status`, `category`, `date`)
  - `GET /api/rentals/{id}`
  - `POST /api/rentals`
  - `POST /api/rentals/{id}/pickup`
  - `POST /api/rentals/{id}/extend`
  - `POST /api/rentals/{id}/return`
  - `GET /api/reports/returns` (query: `from`, `to`)

---

## 3. Quy tắc xử lý Exception & HTTP Status Code

- Mọi lỗi nghiệp vụ hoặc đầu vào phải ném `ApiException(HttpStatus, message)` và được xử lý tập trung tại `GlobalExceptionHandler`.
- **Định dạng response lỗi thống nhất:**
  ```json
  {"error": "Error message"}
  ```
- **Quy tắc mã HTTP:**
  - `200 OK`: Truy vấn hoặc thao tác cập nhật/chuyển trạng thái thành công.
  - `201 Created`: Tạo mới tài nguyên (`POST /api/rentals`).
  - `400 Bad Request`: Dữ liệu đầu vào sai định dạng, thiếu tham số bắt buộc, ngày không tồn tại (VD: `2026-02-30`), enum không hợp lệ, số âm, `from > to`, `addedDays > 7`, JSON lỗi. **Tuyệt đối không để đầu vào sai gây `500 Internal Server Error`.**
  - `404 Not Found`: Không tìm thấy tài nguyên (`deviceId` hoặc `rentalId` không tồn tại).
  - `409 Conflict`: Vi phạm trạng thái hoặc quy tắc nghiệp vụ (sai trạng thái đơn, nhận máy ngoài kỳ thuê, gia hạn đơn quá hạn, vượt quá 2 lần gia hạn, trùng lịch thiết bị).

---

## 4. Quy tắc Transaction & Toàn vẹn dữ liệu

- Mọi nghiệp vụ ghi nhiều bảng hoặc cập nhật trạng thái quan trọng (`createRental`, `pickUpRental`, `extendRental`, `returnRental`) phải được đánh dấu `@Transactional`.
- Riêng `extendRental` bắt buộc chạy trong một transaction duy nhất để cập nhật `rentals` và chèn bản ghi `extension_logs` đồng bộ; nếu một bước lỗi thì rollback toàn bộ.
- Lịch sử gia hạn **bắt buộc lưu vào MySQL** (`extension_logs`), không lưu trong bộ nhớ RAM.

---

## 5. Quy tắc kiểm tra dữ liệu đầu vào

- Ngày tháng phải được parse nghiêm ngặt theo định dạng `YYYY-MM-DD` (regex `^\d{4}-\d{2}-\d{2}$` + `LocalDate.parse` với calendar validation).
- Kiểm tra `null`, chuỗi rỗng/blank, kiểu dữ liệu sai (VD: chuỗi không phải số cho `damageFee` hoặc path variable `id` sai kiểu → `400`).
- Các giá trị tiền tệ là số nguyên `int` (VND), không âm.

---

## 6. Quy tắc không hardcode & Bảo vệ bí mật

- **Không hardcode dữ liệu nghiệp vụ:** Không hardcode ID thiết bị, ID đơn thuê, tên khách, giá thuê hay ngày tháng từ dữ liệu mẫu vào logic xử lý.
- **Ngày hệ thống (`TODAY`):** Luôn đọc từ cấu hình `lenshub.today` (`LENSHUB_TODAY` trong `.env`, mặc định `2026-12-21`). Không thay đổi `LENSHUB_TODAY=2026-12-21`.
- **Bảo vệ `.env`:**
  - Không bao giờ `git add` hoặc commit file `.env`.
  - Kiểm tra `.gitignore` luôn chứa `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
  - Không ghi mật khẩu MySQL, token hay bí mật vào mã nguồn, tài liệu hoặc `submission.md`.

---

## 7. Quy tắc viết Test, Phạm vi sửa & Kiểm chứng

- **Test-Driven & Verification:** Viết test tự động (JUnit 5 / Spring Boot Test / MockMvc) bao phủ đầy đủ happy path, boundary, error cases và regression.
- **Không sửa ngoài phạm vi:**
  - Không sửa `sample-agent.diff`.
  - Không phá vỡ các chức năng starter-kit đang hoạt động (`GET /api/health`, `GET /api/devices`, `GET /api/rentals`, `POST /api/rentals`).
  - Không viết lại toàn bộ ứng dụng từ đầu.
- **Kiểm chứng trước khi hoàn thành:**
  - Chạy toàn bộ test backend (`./gradlew test`) và xác nhận PASS thực tế.
  - Chạy `npm run build` trong `frontend/` và xác nhận build thành công.
  - Chạy ứng dụng thật với MySQL 8, kiểm thử API thực tế và kiểm tra giao diện trên trình duyệt (không lỗi console).
  - Không bao giờ bịa đặt output test hoặc báo hoàn thành khi chưa chạy kiểm chứng thật.
