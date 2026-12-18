-- Reset the whole database (also removes tables you created yourself), then reload sample data.
-- Stop the backend before running this file, start it again afterwards.
DROP DATABASE IF EXISTS lenshub_db;
CREATE DATABASE lenshub_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE lenshub_db;

CREATE TABLE devices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  category VARCHAR(10) NOT NULL,
  daily_rate INT NOT NULL,
  deposit INT NOT NULL
);

CREATE TABLE rentals (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id BIGINT NOT NULL,
  customer_name VARCHAR(100) NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  rental_fee INT NOT NULL,
  deposit INT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'RESERVED',
  extension_count INT NOT NULL DEFAULT 0,
  extension_fee INT NOT NULL DEFAULT 0,
  late_fee INT NOT NULL DEFAULT 0,
  damage_fee INT NOT NULL DEFAULT 0,
  refund_amount INT NOT NULL DEFAULT 0,
  extra_charge INT NOT NULL DEFAULT 0,
  returned_date DATE NULL,
  CONSTRAINT fk_rentals_device FOREIGN KEY (device_id) REFERENCES devices(id)
);

-- Default system date (LENSHUB_TODAY): 2026-12-21

INSERT INTO devices (id, name, category, daily_rate, deposit) VALUES
  (1, 'Canon EOS R6', 'CAMERA', 300000, 1000000),
  (2, 'Sony A7 IV', 'CAMERA', 350000, 1200000),
  (3, 'Fujifilm X-T5', 'CAMERA', 250000, 800000),
  (4, 'Canon RF 24-70mm', 'LENS', 150000, 600000),
  (5, 'Sony FE 85mm', 'LENS', 120000, 500000),
  (6, 'Sigma 35mm Art', 'LENS', 100000, 400000);

INSERT INTO rentals (id, device_id, customer_name, start_date, end_date, rental_fee, deposit, status, extension_count, extension_fee, late_fee, damage_fee, refund_amount, extra_charge, returned_date) VALUES
  ( 1, 1, 'Nguyen Minh Anh', '2026-12-21', '2026-12-23', 900000, 1000000, 'RESERVED', 0, 0, 0, 0, 0, 0, NULL),
  ( 2, 2, 'Tran Quoc Bao', '2026-12-24', '2026-12-26', 1050000, 1200000, 'RESERVED', 0, 0, 0, 0, 0, 0, NULL),
  ( 3, 3, 'Le Thu Ha', '2026-12-19', '2026-12-22', 1000000, 800000, 'PICKED_UP', 0, 0, 0, 0, 0, 0, NULL),
  ( 4, 4, 'Pham Gia Huy', '2026-12-23', '2026-12-25', 450000, 600000, 'RESERVED', 0, 0, 0, 0, 0, 0, NULL),
  ( 5, 4, 'Do Hai Nam', '2026-12-28', '2026-12-30', 450000, 600000, 'RESERVED', 0, 0, 0, 0, 0, 0, NULL),
  ( 6, 5, 'Vo Lan Chi', '2026-12-20', '2026-12-22', 360000, 500000, 'PICKED_UP', 0, 0, 0, 0, 0, 0, NULL),
  ( 7, 6, 'Hoang Duc Anh', '2026-12-18', '2026-12-23', 600000, 400000, 'PICKED_UP', 0, 0, 0, 0, 0, 0, NULL),
  ( 8, 6, 'Bui Thanh Mai', '2026-12-24', '2026-12-25', 200000, 400000, 'RESERVED', 0, 0, 0, 0, 0, 0, NULL),
  ( 9, 3, 'Dang Quang Vinh', '2026-12-26', '2026-12-29', 500000, 800000, 'RESERVED', 2, 500000, 0, 0, 0, 0, NULL),
  (10, 1, 'Ngo Bao Chau', '2026-12-16', '2026-12-19', 1200000, 1000000, 'PICKED_UP', 0, 0, 0, 0, 0, 0, NULL),
  (11, 2, 'Ly Hoang Yen', '2026-12-12', '2026-12-16', 1750000, 1200000, 'PICKED_UP', 0, 0, 0, 0, 0, 0, NULL),
  (12, 5, 'Trinh Van Long', '2026-12-23', '2026-12-24', 240000, 500000, 'CANCELLED', 0, 0, 0, 0, 0, 0, NULL),
  (13, 1, 'Mai Phuong Thao', '2026-12-08', '2026-12-10', 900000, 1000000, 'RETURNED', 0, 0, 0, 0, 1000000, 0, '2026-12-10'),
  (14, 4, 'Cao Minh Tri', '2026-12-12', '2026-12-14', 450000, 600000, 'RETURNED', 0, 0, 150000, 0, 450000, 0, '2026-12-16'),
  (15, 5, 'Phan Ngoc Han', '2026-12-13', '2026-12-15', 240000, 500000, 'RETURNED', 1, 120000, 240000, 80000, 180000, 0, '2026-12-18'),
  (16, 2, 'Duong Thu Trang', '2026-12-01', '2026-12-04', 1400000, 1200000, 'RETURNED', 0, 0, 0, 0, 1200000, 0, '2026-12-04'),
  (17, 6, 'Kieu Anh Tuan', '2026-12-10', '2026-12-12', 300000, 400000, 'RETURNED', 0, 0, 400000, 0, 0, 0, '2026-12-20'),
  (18, 3, 'Ha Thi Lan', '2026-12-15', '2026-12-17', 750000, 800000, 'CANCELLED', 0, 0, 0, 0, 0, 0, NULL),
  (19, 2, 'Lam Quoc Viet', '2026-12-28', '2026-12-31', 1400000, 1200000, 'RESERVED', 0, 0, 0, 0, 0, 0, NULL),
  (20, 5, 'To Gia Bao', '2026-12-26', '2026-12-27', 240000, 500000, 'RESERVED', 0, 0, 0, 0, 0, 0, NULL);
