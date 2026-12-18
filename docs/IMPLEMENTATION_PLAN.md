# IMPLEMENTATION_PLAN.md — Kế hoạch triển khai LensHub Rental

Kế hoạch triển khai theo từng giai đoạn, tuân thủ nguyên tắc làm việc theo từng commit sạch và kiểm chứng sau mỗi bước.

---

## Giai đoạn 0: Chuẩn bị Git & Tài liệu
- Khởi tạo Git repository tại `lenshub-rental/` với commit đầu tiên là toàn bộ starter-kit nguyên bản (`chore: initial starter-kit`).
- Tạo bộ tài liệu:
  - `AGENTS.md`
  - `docs/SPECIFICATION.md`
  - `docs/IMPLEMENTATION_PLAN.md`
  - `docs/TEST_PLAN.md`
- **Commit 1:** `docs: add project conventions specification and implementation plan`

---

## Giai đoạn 1: Chức năng 4.1 — Bộ lọc & Quy trình nhận máy
### Backend (`backend/`)
- `RentalService.listRentals(statusFilter, categoryFilter, dateFilter)`:
  - Validate `status` (enum `RentalStatus` → 400 nếu sai).
  - Validate `category` (enum `DeviceCategory` → 400 nếu sai), lọc theo `rental.getDevice().getCategory()`.
  - Parse `date` bằng `parseStrictDate(dateFilter, "date")` (→ 400 nếu sai định dạng/ngày không tồn tại).
  - Sửa điều kiện lọc ngày thành inclusive cả hai đầu: `!r.getStartDate().isAfter(targetDate) && !r.getEndDate().isBefore(targetDate)`.
- `RentalService.pickUpRental(Long rentalId)`:
  - Tìm đơn (404 nếu không thấy).
  - Kiểm tra `status == RESERVED` (409 nếu sai).
  - Kiểm tra `!today.isBefore(startDate) && !today.isAfter(endDate)` (409 nếu ngoài kỳ thuê).
  - Cập nhật `status = PICKED_UP` trong `@Transactional`.
- `RentalController`:
  - Thêm `@RequestParam(required = false) String category` vào `GET /api/rentals`.
  - Thêm `POST /api/rentals/{id}/pickup`.
- `GlobalExceptionHandler`:
  - Bổ sung handler cho `MethodArgumentTypeMismatchException` và `MissingServletRequestParameterException` để luôn trả `400 {"error": "..."}`.

### Frontend (`frontend/`)
- `rentalsApi.js`: Cập nhật `fetchRentals({ status, category, date })`, thêm `pickUpRental(id)`.
- `App.jsx`: Thêm dropdown lọc `category` (`CAMERA`/`LENS`), nút **Nhận máy** cho đơn `RESERVED`, trạng thái loading & xử lý lỗi.

- **Commit 2:** `fix: implement rental filters and pickup workflow`

---

## Giai đoạn 2: Chức năng 4.2 — Gia hạn đơn thuê & Lịch sử gia hạn (MySQL)
### Database & Backend (`backend/`)
- Tạo Entity `ExtensionLog` ánh xạ bảng `extension_logs` (PK `id`, FK `rental_id` → `rentals(id)`, index `idx_extension_logs_rental_id`, các cột `old_end_date`, `new_end_date`, `added_days`, `fee`, `created_at`).
- Tạo `ExtensionLogRepository` với `findByRentalIdOrderByIdAsc(Long rentalId)`.
- Tạo DTO `ExtendRentalRequest` (`newEndDate`).
- `RentalService.getRentalDetail(Long rentalId)` → trả `rental` và `history`.
- `RentalService.extendRental(Long rentalId, String rawNewEndDate)` với `@Transactional`:
  - Validate ngày mới (`400`), tồn tại (`404`), trạng thái `RESERVED`/`PICKED_UP` (`409`), `newEndDate > oldEndDate` (`400`), `addedDays <= 7` (`400`), chưa quá hạn `oldEndDate >= TODAY` (`409`), `extensionCount < 2` (`409`).
  - Kiểm tra trùng lịch inclusive với các đơn active khác cùng thiết bị trên `[oldEndDate + 1, newEndDate]` (`409`).
  - Tính phí lũy tiến: 3 ngày đầu 100%, từ ngày 4 trở đi 80%.
  - Cập nhật `Rental` + lưu `ExtensionLog`, trả `{ rental, fee, history }`.
- `RentalController`:
  - Thêm `GET /api/rentals/{id}`.
  - Thêm `POST /api/rentals/{id}/extend`.

### Frontend (`frontend/`)
- `rentalsApi.js`: Thêm `fetchRentalDetail(id)`, `extendRental(id, newEndDate)`.
- `App.jsx`: Thêm khu vực/modal **Gia hạn** + **Xem lịch sử gia hạn** lấy từ backend, hiển thị số lần đã gia hạn, phí gia hạn, và giữ lịch sử khi reload trang.

- **Commit 3:** `feat: implement rental extension and extension history`

---

## Giai đoạn 3: Chức năng 4.3 — Trả máy, Quyết toán tiền cọc & Báo cáo
### Backend (`backend/`)
- Tạo DTO `ReturnRentalRequest` (dùng `Object`/`JsonNode` hoặc custom validation chặt để đảm bảo `damageFee` là số nguyên `>= 0`, không chấp nhận chuỗi/số thập phân/số âm → `400`).
- Tạo DTO `ReturnReportResponse` (`from`, `to`, `totalReturned`, `lateReturned`, `lateRate`, `revenue`).
- `RentalService.returnRental(Long rentalId, Integer damageFee)` với `@Transactional`:
  - Kiểm tra `damageFee >= 0` (`400`), tồn tại (`404`), `status == PICKED_UP` (`409`).
  - Tính `lateDays = max(0, TODAY - endDate)` (trả sớm → `lateDays = 0`, không hoàn tiền thuê).
  - Tính `lateFee` (ngày 1–2: 50%/ngày, ngày 3+: 100%/ngày, trần = `deposit`).
  - Tính `refundAmount`, `extraCharge`.
  - Cập nhật `Rental` (`RETURNED`, `returnedDate = TODAY`, các khoản phí) và trả kết quả quyết toán.
- `RentalService.getReturnReport(String rawFrom, String rawTo)`:
  - Validate `from`, `to` bắt buộc, hợp lệ, `from <= to` (`400`).
  - Truy vấn các đơn `RETURNED` có `from <= returnedDate <= to`.
  - Tính `totalReturned`, `lateReturned`, `lateRate`, `revenue`.
- Tạo `ReportController` (`GET /api/reports/returns`).
- Cập nhật `RentalController` (`POST /api/rentals/{id}/return`).

### Frontend (`frontend/`)
- `rentalsApi.js`: Thêm `returnRental(id, damageFee)`, `fetchReturnReport(from, to)`.
- `App.jsx`:
  - Thêm form/modal **Trả máy** nhập `damageFee` (mặc định 0) và hiển thị chi tiết quyết toán (`lateFee`, `damageFee`, `refundAmount`, `extraCharge`).
  - Thêm mục **Báo cáo trả máy** chọn `from`, `to`, nút xem báo cáo, hiển thị `totalReturned`, `lateReturned`, `lateRate`, `revenue`.
  - Hoàn thiện UI/UX: responsive, loading state, chống double-click, thông báo rõ ràng.

- **Commit 4:** `feat: implement return settlement and reports`

---

## Giai đoạn 4: Kiểm thử, Phản biện `sample-agent.diff`, Submission & Final Verification
- Viết bộ test tự động đầy đủ cho Backend (`RentalApiIntegrationTest` / `RentalServiceTest`) bao phủ toàn bộ 7.1–7.5.
- Chạy `./gradlew test` và `npm run build`.
- Chạy thực tế Backend + MySQL 8 + Frontend, ghi nhận bằng chứng thật cho 4.1, 4.2, 4.3 (bao gồm restart backend kiểm tra persistence lịch sử gia hạn).
- Phân tích chính xác 3 lỗi nghiệp vụ trong `sample-agent.diff` (không sửa file này).
- Điền đầy đủ `submission.md`.
- **Commit 5:** `test: add integration tests and complete submission evidence`
- Kiểm tra cuối cùng: `git log`, `git diff --stat`, `git status`, `.env` không bị track, `sample-agent.diff` nguyên vẹn.
