# SPECIFICATION.md — Đặc tả nghiệp vụ LensHub Rental

Tài liệu này mô tả đầy đủ các quy tắc nghiệp vụ, thiết kế API, cấu trúc dữ liệu và các quyết định thiết kế cho hệ thống **LensHub Rental** (AIDD Hackathon 01 — Exam 02).

---

## A. Quy tắc nghiệp vụ cốt lõi (Business Rules)

1. **Kỳ thuê (Rental Period):** Tính **bao gồm cả hai đầu** (`startDate` và `endDate`).
2. **Số ngày thuê:** `days = (endDate - startDate) + 1`. Tối đa 14 ngày cho đơn tạo mới.
3. **Tiền thuê ban đầu:** `rentalFee = days × dailyRate`.
4. **Quy tắc trùng lịch (Overlap):** Hai đơn thuê cùng một thiết bị (`device_id`) bị trùng lịch nếu có ít nhất 1 ngày giao nhau (tính cả hai đầu):
   ```
   startA <= endB  AND  startB <= endA
   ```
5. **Trạng thái giữ thiết bị:**
   - Giữ thiết bị (Active): `RESERVED`, `PICKED_UP`.
   - Không giữ thiết bị: `CANCELLED`, `RETURNED`.
6. **Đơn vị tiền tệ:** Số nguyên VND (`int`).
7. **Ngày hệ thống (`TODAY`):** Lấy từ biến môi trường `LENSHUB_TODAY` trong `.env` (mặc định `2026-12-21`).

---

## B. Quy tắc xử lý lỗi (Error Handling)

Mọi phản hồi lỗi đều trả về JSON thống nhất:

```json
{
  "error": "Error message"
}
```

| HTTP Status | Ý nghĩa | Ví dụ |
|---|---|---|
| `400 Bad Request` | Dữ liệu đầu vào không hợp lệ | Ngày sai định dạng hoặc không tồn tại (`2026-02-30`), `category` không hợp lệ, `newEndDate <= endDate`, `addedDays > 7`, `damageFee < 0` hoặc sai kiểu, thiếu `from`/`to` hoặc `from > to` |
| `404 Not Found` | Không tìm thấy tài nguyên | `rentalId` hoặc `deviceId` không tồn tại |
| `409 Conflict` | Vi phạm trạng thái hoặc quy tắc nghiệp vụ | Nhận máy không ở trạng thái `RESERVED` hoặc ngoài kỳ thuê, gia hạn đơn `CANCELLED`/`RETURNED`/quá hạn/đủ 2 lần/trùng lịch, trả máy không ở trạng thái `PICKED_UP` |

---

## C. Chức năng 4.1 — Lọc danh sách đơn thuê và Nhận máy

### C.1 Sửa lỗi lọc theo ngày & bổ sung lọc theo loại thiết bị

- **Endpoint:** `GET /api/rentals`
- **Query parameters (tùy chọn, có thể kết hợp đồng thời):**
  - `status`: `RESERVED` | `PICKED_UP` | `RETURNED` | `CANCELLED`. Nếu không hợp lệ → `400`.
  - `category`: `CAMERA` | `LENS`. Lọc theo `rental.device.category` thực tế trong database. Nếu không hợp lệ → `400`.
  - `date`: `YYYY-MM-DD`. Trả về tất cả đơn thỏa `startDate <= date <= endDate` (**bao gồm cả ngày kết thúc** `endDate`). Nếu sai định dạng hoặc ngày không tồn tại → `400` (không được trả `500`).
- **Response (`200 OK`):**
  ```json
  { "rentals": [ ... ] }
  ```

### C.2 Nhận máy (Pick-up)

- **Endpoint:** `POST /api/rentals/{id}/pickup`
- **Điều kiện:**
  1. Đơn tồn tại (không tồn tại → `404`).
  2. Trạng thái hiện tại bắt buộc là `RESERVED` (khác → `409`).
  3. `TODAY` nằm trong khoảng `[startDate, endDate]` tính cả hai đầu (`startDate <= TODAY <= endDate`). Nếu `TODAY < startDate` hoặc `TODAY > endDate` → `409`.
- **Kết quả (`200 OK`):**
  - Cập nhật `status = PICKED_UP` trong MySQL.
  - Trả về `{"rental": { ... }}`.

---

## D. Chức năng 4.2 — Gia hạn đơn thuê và Lịch sử gia hạn

### D.1 API Xem chi tiết đơn và lịch sử gia hạn

- **Endpoint:** `GET /api/rentals/{id}`
- **Response (`200 OK`):**
  ```json
  {
    "rental": { ... },
    "history": [
      {
        "id": 1,
        "rentalId": 3,
        "oldEndDate": "2026-12-22",
        "newEndDate": "2026-12-25",
        "addedDays": 3,
        "fee": 750000,
        "createdAt": "2026-12-21"
      }
    ]
  }
  ```
- Không tìm thấy đơn → `404`.

### D.2 API Gia hạn đơn thuê

- **Endpoint:** `POST /api/rentals/{id}/extend`
- **Request Body:**
  ```json
  {
    "newEndDate": "2026-12-27"
  }
  ```
- **Điều kiện kiểm tra:**
  1. `newEndDate` phải là ngày hợp lệ `YYYY-MM-DD` (sai/thiếu → `400`).
  2. Đơn tồn tại (không tồn tại → `404`).
  3. Trạng thái đơn phải là `RESERVED` hoặc `PICKED_UP` (`RETURNED`/`CANCELLED` → `409`).
  4. `newEndDate` phải sau `endDate` hiện tại (`newEndDate > oldEndDate`) (không thỏa → `400`).
  5. Số ngày thêm `addedDays = ChronoUnit.DAYS.between(oldEndDate, newEndDate)` tối đa `7` ngày (`addedDays > 7` → `400`).
  6. Đơn chưa quá hạn: `oldEndDate >= TODAY` (`oldEndDate < TODAY` → `409`).
  7. Số lần đã gia hạn < 2: `extensionCount < 2` (`extensionCount >= 2` → `409`).
  8. Không trùng lịch với bất kỳ đơn nào khác (`other.id != rental.id`) có cùng `device_id` và trạng thái trong `{RESERVED, PICKED_UP}` trên khoảng ngày gia hạn `[oldEndDate + 1, newEndDate]` (tương đương kiểm tra giao nhau bao gồm cả hai đầu với khoảng thuê mới `[startDate, newEndDate]`):
     ```
     other.startDate <= newEndDate  AND  other.endDate >= oldEndDate + 1
     ```
     (Nếu trùng → `409`).
- **Công thức phí gia hạn (tính riêng cho từng lần gia hạn):**
  - Ngày thêm thứ 1 đến thứ 3: `100% × dailyRate` mỗi ngày.
  - Từ ngày thêm thứ 4 trở đi: `80% × dailyRate` mỗi ngày.
  - Công thức tổng quát:
    ```
    fullPriceDays = min(addedDays, 3)
    discountedDays = max(0, addedDays - 3)
    fee = fullPriceDays * dailyRate + discountedDays * (dailyRate * 80 / 100)
    ```
    (Dùng phép tính số nguyên/làm tròn chính xác: `Math.round(dailyRate * 0.8)` mỗi ngày giảm hoặc `(dailyRate * 4) / 5`).
  - Ví dụ: `dailyRate = 300,000`, `addedDays = 5` → `3 × 300,000 + 2 × 240,000 = 1,380,000 VND`.
- **Cập nhật dữ liệu (trong `@Transactional`):**
  - `rental.endDate = newEndDate`
  - `rental.extensionCount = rental.extensionCount + 1`
  - `rental.extensionFee = rental.extensionFee + fee`
  - Thêm bản ghi vào bảng `extension_logs` (`rental_id`, `old_end_date`, `new_end_date`, `added_days`, `fee`, `created_at = TODAY`).
- **Response (`200 OK`):**
  ```json
  {
    "rental": { ... },
    "fee": 1380000,
    "history": [ ... ]
  }
  ```

### D.3 Thiết kế bảng MySQL `extension_logs`

```sql
CREATE TABLE extension_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  rental_id BIGINT NOT NULL,
  old_end_date DATE NOT NULL,
  new_end_date DATE NOT NULL,
  added_days INT NOT NULL,
  fee INT NOT NULL,
  created_at DATE NOT NULL,
  INDEX idx_extension_logs_rental_id (rental_id),
  CONSTRAINT fk_extension_logs_rental FOREIGN KEY (rental_id) REFERENCES rentals(id)
);
```

Bảng được ánh xạ qua JPA Entity `ExtensionLog` với `@Table(name = "extension_logs", indexes = ...)` và `@ManyToOne`/`@JoinColumn` hoặc foreign key `fk_extension_logs_rental`, tự động tạo bởi Hibernate `ddl-auto=update`.

---

## E. Chức năng 4.3 — Trả máy, Quyết toán tiền cọc và Báo cáo

### E.1 API Trả máy & Quyết toán

- **Endpoint:** `POST /api/rentals/{id}/return`
- **Request Body (tùy chọn):**
  ```json
  {
    "damageFee": 80000
  }
  ```
- **Điều kiện kiểm tra:**
  1. Nếu body rỗng hoặc `damageFee` không truyền → mặc định `damageFee = 0`.
  2. `damageFee` phải là số nguyên `>= 0`. Nếu âm, số thập phân hoặc sai kiểu (chuỗi không phải số) → `400`.
  3. Đơn tồn tại (không tồn tại → `404`).
  4. Trạng thái hiện tại bắt buộc là `PICKED_UP` (khác → `409`).
- **Công thức tính phí trễ:**
  - `lateDays = max(0, ChronoUnit.DAYS.between(endDate, TODAY))`
  - Nếu `lateDays == 0`: `rawLateFee = 0`
  - Ngày trễ thứ 1 và thứ 2: mỗi ngày `50% × dailyRate` (`halfRate = Math.round(dailyRate * 0.5)` hoặc `dailyRate / 2`).
  - Từ ngày trễ thứ 3 trở đi: mỗi ngày `100% × dailyRate`.
  - Công thức:
    ```
    halfPriceDays = min(lateDays, 2)
    fullPriceDays = max(0, lateDays - 2)
    rawLateFee = halfPriceDays * (dailyRate / 2) + fullPriceDays * dailyRate
    lateFee = min(rawLateFee, deposit)
    ```
- **Công thức quyết toán tiền cọc:**
  - `totalCharge = lateFee + damageFee`
  - `refundAmount = max(0, deposit - totalCharge)`
  - `extraCharge = max(0, totalCharge - deposit)`
- **Cập nhật dữ liệu (trong `@Transactional`):**
  - `rental.lateFee = lateFee`
  - `rental.damageFee = damageFee`
  - `rental.refundAmount = refundAmount`
  - `rental.extraCharge = extraCharge`
  - `rental.status = RETURNED`
  - `rental.returnedDate = TODAY`
- **Hậu điều kiện:** Sau khi `RETURNED`, mọi thao tác `pickup`, `extend` hoặc `return` lại đều bị chặn với `409 Conflict`.
- **Response (`200 OK`):**
  ```json
  {
    "rental": { ... },
    "lateDays": 2,
    "lateFee": 300000,
    "damageFee": 80000,
    "refundAmount": 620000,
    "extraCharge": 0
  }
  ```

### E.2 API Báo cáo trả máy

- **Endpoint:** `GET /api/reports/returns?from=YYYY-MM-DD&to=YYYY-MM-DD`
- **Điều kiện kiểm tra:**
  1. Bắt buộc có cả `from` và `to` (thiếu → `400`).
  2. `from` và `to` phải là ngày hợp lệ `YYYY-MM-DD` (sai → `400`).
  3. `from <= to` (`from.isAfter(to)` → `400`).
- **Phạm vi dữ liệu:** Các đơn có `status == RETURNED` và `returnedDate != null` thỏa `from <= returnedDate <= to` (tính cả hai đầu).
- **Công thức tổng hợp:**
  - `totalReturned`: tổng số đơn thỏa điều kiện.
  - `lateReturned`: số đơn trong tập trên có trả trễ (`returnedDate.isAfter(endDate)` / `lateFee > 0`).
  - `lateRate`: nếu `totalReturned == 0` thì `0`; ngược lại `(int) Math.round(lateReturned * 100.0 / totalReturned)`.
  - `revenue`: tổng `rentalFee + extensionFee + lateFee + damageFee` của các đơn trong báo cáo (kiểu `long` hoặc `int`, trả số nguyên VND).
- **Response (`200 OK`):**
  ```json
  {
    "from": "2026-12-01",
    "to": "2026-12-31",
    "totalReturned": 5,
    "lateReturned": 3,
    "lateRate": 60,
    "revenue": 4280000
  }
  ```

---

## F. Quyết định nghiệp vụ: Trường hợp khách trả máy sớm (Early Return)

**Câu hỏi nghiệp vụ:** Nếu khách hàng trả máy trước ngày `endDate` (`TODAY < endDate`), có hoàn lại tiền thuê của những ngày chưa sử dụng hay không?

**Quyết định được chọn:** **KHÔNG hoàn lại tiền thuê của những ngày chưa sử dụng.**

**Lý do và quy tắc triển khai:**
1. Phí thuê (`rentalFee`) được xác định và chốt khi tạo đơn dựa trên toàn bộ kỳ thuê đã đặt (và thiết bị đã được giữ lịch cho khách trong khoảng thời gian đó).
2. Khi khách trả máy sớm (`TODAY < endDate`):
   - `rentalFee` và `extensionFee` giữ nguyên không thay đổi.
   - `lateDays = 0` và `lateFee = 0`.
   - Tiền cọc vẫn được quyết toán bình thường dựa trên `damageFee`: `refundAmount = max(0, deposit - damageFee)`, `extraCharge = max(0, damageFee - deposit)`.
   - Trạng thái chuyển thành `RETURNED`, `returnedDate = TODAY`.
3. Cách xử lý này đảm bảo tính nhất quán trong kế toán/báo cáo doanh thu, tránh phát sinh quy trình hoàn tiền ngoài phạm vi nghiệp vụ và dễ kiểm chứng.
