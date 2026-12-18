# TEST_PLAN.md — Kế hoạch kiểm thử LensHub Rental

Tài liệu này liệt kê toàn bộ các ca kiểm thử (Backend tự động, API thực tế với MySQL 8, và Frontend UI) cho dự án **LensHub Rental**.

---

## 1. Kiểm thử mục 4.1 — Lọc đơn thuê & Nhận máy

| ID | Tên ca kiểm thử | Input / Thao tác | Kết quả mong đợi |
|---|---|---|---|
| T4.1-01 | Lọc ngày bao gồm `endDate` | `GET /api/rentals?date=2026-12-22` | `200`, có đơn #3 (`12-19..12-22`), #6 (`12-20..12-22`) cùng các đơn chứa `12-22` |
| T4.1-02 | Lọc ngày sai định dạng / không tồn tại | `GET /api/rentals?date=2026-02-30` và `date=abc` | `400`, `{"error": "..."}` (không phải 500) |
| T4.1-03 | Lọc theo loại `CAMERA` | `GET /api/rentals?category=CAMERA` | `200`, mọi đơn trả về đều có `device.category == CAMERA` |
| T4.1-04 | Lọc theo loại `LENS` | `GET /api/rentals?category=LENS` | `200`, mọi đơn trả về đều có `device.category == LENS` |
| T4.1-05 | Lọc loại thiết bị sai | `GET /api/rentals?category=DRONE` | `400`, `{"error": "..."}` |
| T4.1-06 | Kết hợp `category + status + date` | `GET /api/rentals?category=LENS&status=PICKED_UP&date=2026-12-22` | `200`, chỉ trả các đơn thỏa đồng thời cả 3 điều kiện (#6, #7) |
| T4.1-07 | Nhận máy thành công | `POST /api/rentals/1/pickup` (`RESERVED`, `12-21..12-23`, `TODAY=12-21`) | `200`, `status == PICKED_UP` |
| T4.1-08 | Nhận máy ngoài kỳ thuê (chưa tới ngày) | `POST /api/rentals/2/pickup` (`RESERVED`, `12-24..12-26`) | `409`, `{"error": "..."}` |
| T4.1-09 | Nhận máy sai trạng thái | `POST /api/rentals/3/pickup` (`PICKED_UP`), `#12` (`CANCELLED`), `#13` (`RETURNED`) | `409`, `{"error": "..."}` |
| T4.1-10 | Nhận máy đơn không tồn tại | `POST /api/rentals/9999/pickup` | `404`, `{"error": "..."}` |

---

## 2. Kiểm thử mục 4.2 — Gia hạn đơn thuê & Lịch sử gia hạn

| ID | Tên ca kiểm thử | Input / Thao tác | Kết quả mong đợi |
|---|---|---|---|
| T4.2-01 | Gia hạn thêm 1 ngày | Đơn #3 (`250,000/ngày`, `end=12-22`) → `newEndDate=2026-12-23` | `200`, `fee = 250,000`, `extensionCount = 1`, có 1 log lịch sử |
| T4.2-02 | Gia hạn thêm 3 ngày | Đơn `dailyRate=300,000`, thêm 3 ngày | `200`, `fee = 900,000` (100% × 3) |
| T4.2-03 | Gia hạn thêm 5 ngày | Đơn #1 (`300,000/ngày`, `end=12-23`) → `newEndDate=2026-12-28` | `200`, `fee = 3×300,000 + 2×240,000 = 1,380,000` |
| T4.2-04 | Gia hạn thêm 7 ngày (biên tối đa) | Thêm đúng 7 ngày | `200`, `fee = 3×rate + 4×(0.8×rate)` |
| T4.2-05 | Gia hạn thêm 8 ngày (vượt tối đa) | Thêm 8 ngày | `400`, `{"error": "..."}` |
| T4.2-06 | `newEndDate` không hợp lệ | `newEndDate="2026-13-45"` hoặc `null` | `400`, `{"error": "..."}` |
| T4.2-07 | `newEndDate <= oldEndDate` | `newEndDate` bằng hoặc trước `endDate` | `400`, `{"error": "..."}` |
| T4.2-08 | Gia hạn đơn quá hạn (`endDate < TODAY`) | Đơn #10 (`end=12-19`, `TODAY=12-21`) | `409`, `{"error": "..."}` |
| T4.2-09 | Gia hạn đơn `CANCELLED` | Đơn #12 | `409`, `{"error": "..."}` |
| T4.2-10 | Gia hạn đơn `RETURNED` | Đơn #13 | `409`, `{"error": "..."}` |
| T4.2-11 | Gia hạn lần thứ 3 | Đơn #9 (`extensionCount = 2`) | `409`, `{"error": "..."}` |
| T4.2-12 | Trùng lịch với đơn khác | Đơn #4 (device 4, `12-23..12-25`) gia hạn tới `2026-12-29` (trùng #5 `12-28..12-30`) | `409`, `{"error": "..."}` |
| T4.2-13 | Biên trùng lịch: đơn khác bắt đầu đúng `newEndDate` | Đơn #4 gia hạn tới `2026-12-28` (đúng `startDate` của #5) | `409`, `{"error": "..."}` |
| T4.2-14 | Kiểm tra lịch sử trong MySQL | `GET /api/rentals/{id}` sau khi gia hạn | `200`, mảng `history` có đủ `rentalId`, `oldEndDate`, `newEndDate`, `addedDays`, `fee`, `createdAt` |
| T4.2-15 | Persistence sau khi restart backend | Restart Spring Boot rồi gọi `GET /api/rentals/{id}` | `200`, lịch sử gia hạn vẫn còn nguyên từ bảng `extension_logs` |

---

## 3. Kiểm thử mục 4.3 — Trả máy, Quyết toán & Báo cáo

| ID | Tên ca kiểm thử | Input / Thao tác | Kết quả mong đợi |
|---|---|---|---|
| T4.3-01 | Trả máy đúng hạn | Đơn `PICKED_UP` có `endDate == TODAY` (hoặc tạo test fixture) | `200`, `lateFee = 0`, `refundAmount = deposit`, `extraCharge = 0`, `status = RETURNED` |
| T4.3-02 | Trả máy sớm (Early Return) | Đơn #3 (`PICKED_UP`, `12-19..12-22`, `TODAY=12-21`, `damageFee=0`) | `200`, `rentalFee` giữ nguyên `1,000,000` (không hoàn tiền thuê), `lateFee = 0`, `refundAmount = 800,000`, `extraCharge = 0`, `returnedDate = 2026-12-21` |
| T4.3-03 | Trả trễ 1 ngày | `lateDays = 1`, `dailyRate = 300,000` | `200`, `lateFee = 150,000` (50%) |
| T4.3-04 | Trả trễ 2 ngày | Đơn #10 (`PICKED_UP`, `end=12-19`, `TODAY=12-21`, `rate=300,000`) | `200`, `lateDays = 2`, `lateFee = 300,000`, `refundAmount = 700,000`, `extraCharge = 0` |
| T4.3-05 | Trả trễ từ 3 ngày (chạm trần cọc) | Đơn #11 (`PICKED_UP`, `end=12-16`, `TODAY=12-21`, `lateDays=5`, `rate=350,000`, `deposit=1,200,000`) | `rawLateFee = 2×175,000 + 3×350,000 = 1,400,000` → capped `lateFee = 1,200,000`, `refundAmount = 0`, `extraCharge = 0` |
| T4.3-06 | Trả máy có `damageFee` (vượt cọc → có `extraCharge`) | Đơn #11 với `damageFee = 250,000` | `200`, `lateFee = 1,200,000`, `damageFee = 250,000`, `refundAmount = 0`, `extraCharge = 250,000` |
| T4.3-07 | Trả máy không nhập `damageFee` | `POST /api/rentals/{id}/return` với body `{}` hoặc không body | `200`, `damageFee = 0` |
| T4.3-08 | `damageFee` âm | `{"damageFee": -50000}` | `400`, `{"error": "..."}` |
| T4.3-09 | `damageFee` sai định dạng | `{"damageFee": "abc"}` hoặc `{"damageFee": 12.5}` | `400`, `{"error": "..."}` |
| T4.3-10 | Trả đơn `RESERVED` | Đơn #1 (`RESERVED`) | `409`, `{"error": "..."}` |
| T4.3-11 | Trả đơn không tồn tại | `POST /api/rentals/9999/return` | `404`, `{"error": "..."}` |
| T4.3-12 | Chặn `pickup` và `extend` sau khi `RETURNED` | Gọi `pickup` và `extend` trên đơn vừa trả | Cả hai đều trả `409` |

---

## 4. Kiểm thử Báo cáo trả máy

| ID | Tên ca kiểm thử | Input / Thao tác | Kết quả mong đợi |
|---|---|---|---|
| T4.4-01 | Báo cáo có dữ liệu (dữ liệu mẫu ban đầu) | `GET /api/reports/returns?from=2026-12-01&to=2026-12-31` | `200`, `totalReturned = 5`, `lateReturned = 3`, `lateRate = 60`, `revenue = 4,280,000` |
| T4.4-02 | Báo cáo không có dữ liệu | `GET /api/reports/returns?from=2026-01-01&to=2026-01-31` | `200`, `totalReturned = 0`, `lateReturned = 0`, `lateRate = 0`, `revenue = 0` |
| T4.4-03 | Thiếu `from` hoặc thiếu `to` | `GET /api/reports/returns?from=2026-12-01` | `400`, `{"error": "..."}` |
| T4.4-04 | Ngày sai định dạng | `GET /api/reports/returns?from=2026-12-99&to=2026-12-31` | `400`, `{"error": "..."}` |
| T4.4-05 | `from > to` | `GET /api/reports/returns?from=2026-12-31&to=2026-12-01` | `400`, `{"error": "..."}` |

---

## 5. Kiểm thử hồi quy (Regression) & Frontend

- `GET /api/health` trả `{"ok": true, "today": "2026-12-21"}`.
- `GET /api/devices` trả đủ 6 thiết bị mẫu.
- `POST /api/rentals` tạo đơn hợp lệ (`201`) và chặn trùng lịch (`409`).
- `npm run build` trong `frontend/` thành công không lỗi.
- Trên trình duyệt: tạo đơn, lọc kết hợp `status + category + date`, nhận máy, gia hạn + xem lịch sử sau khi reload, trả máy + xem quyết toán, xem báo cáo trả máy; không có lỗi đỏ trên Browser Console.
