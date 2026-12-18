import { useEffect, useState } from "react";
import {
  createRental,
  extendRental,
  fetchDevices,
  fetchHealth,
  fetchRentalDetail,
  fetchRentals,
  fetchReturnReport,
  pickUpRental,
  returnRental,
} from "./api/rentalsApi";

const INITIAL_FORM = {
  deviceId: "1",
  customerName: "",
  startDate: "2026-12-24",
  endDate: "2026-12-25",
};

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  PICKED_UP: "Đang thuê",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const CATEGORY_LABELS = {
  CAMERA: "Camera",
  LENS: "Ống kính",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [devices, setDevices] = useState([]);
  const [rentals, setRentals] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", category: "", date: "" });
  const [banner, setBanner] = useState(null);

  const [creating, setCreating] = useState(false);
  const [loadingList, setLoadingList] = useState(false);
  const [actionBusyId, setActionBusyId] = useState(null);

  // Extension modal / panel state
  const [extendModal, setExtendModal] = useState(null); // { rental, history, newEndDate, lastFee }
  const [extendLoading, setExtendLoading] = useState(false);

  // Return modal / panel state
  const [returnModal, setReturnModal] = useState(null); // { rental, damageFee, settlement }
  const [returnLoading, setReturnLoading] = useState(false);

  // Report state
  const [reportRange, setReportRange] = useState({ from: "2026-12-01", to: "2026-12-31" });
  const [report, setReport] = useState(null);
  const [reportLoading, setReportLoading] = useState(false);

  async function refreshList(nextFilters = filters) {
    setLoadingList(true);
    try {
      const [healthData, rentalsData] = await Promise.all([fetchHealth(), fetchRentals(nextFilters)]);
      setToday(healthData.today);
      setRentals(rentalsData.rentals);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setLoadingList(false);
    }
  }

  useEffect(() => {
    refreshList();
    fetchDevices()
      .then((data) => {
        setDevices(data.devices);
        if (data.devices.length > 0) {
          setForm((prev) => ({ ...prev, deviceId: String(data.devices[0].id) }));
        }
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    if (creating) return;
    setCreating(true);
    setBanner(null);
    try {
      const data = await createRental({ ...form, deviceId: Number(form.deviceId) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.rental.id} thành công.` });
      setForm((prev) => ({ ...INITIAL_FORM, deviceId: prev.deviceId }));
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setCreating(false);
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  function resetFilters() {
    const next = { status: "", category: "", date: "" };
    setFilters(next);
    refreshList(next);
  }

  async function handlePickUp(rental) {
    if (actionBusyId !== null) return;
    setActionBusyId(rental.id);
    setBanner(null);
    try {
      await pickUpRental(rental.id);
      setBanner({ type: "ok", text: `Đơn #${rental.id} đã chuyển sang trạng thái Đang thuê (PICKED_UP).` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setActionBusyId(null);
    }
  }

  async function openExtendModal(rental) {
    if (actionBusyId !== null) return;
    setActionBusyId(rental.id);
    setBanner(null);
    try {
      const detail = await fetchRentalDetail(rental.id);
      const currentEnd = detail.rental.endDate;
      setExtendModal({
        rental: detail.rental,
        history: detail.history || [],
        newEndDate: currentEnd,
        lastFee: null,
      });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setActionBusyId(null);
    }
  }

  async function handleExtendSubmit(event) {
    event.preventDefault();
    if (!extendModal || extendLoading) return;
    setExtendLoading(true);
    setBanner(null);
    try {
      const data = await extendRental(extendModal.rental.id, extendModal.newEndDate);
      setExtendModal({
        rental: data.rental,
        history: data.history || [],
        newEndDate: data.rental.endDate,
        lastFee: data.fee,
      });
      setBanner({
        type: "ok",
        text: `Gia hạn đơn #${data.rental.id} thành công. Phí gia hạn: ${money(data.fee)}.`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setExtendLoading(false);
    }
  }

  function openReturnModal(rental) {
    setBanner(null);
    setReturnModal({
      rental,
      damageFee: "0",
      settlement: null,
    });
  }

  async function handleReturnSubmit(event) {
    event.preventDefault();
    if (!returnModal || returnLoading) return;
    const parsedDamage = returnModal.damageFee === "" ? 0 : Number(returnModal.damageFee);
    if (!Number.isInteger(parsedDamage) || parsedDamage < 0) {
      setBanner({ type: "err", text: "Phí hư hỏng phải là số nguyên không âm." });
      return;
    }
    setReturnLoading(true);
    setBanner(null);
    try {
      const data = await returnRental(returnModal.rental.id, parsedDamage);
      setReturnModal((prev) => ({
        ...prev,
        rental: data.rental,
        settlement: {
          lateDays: data.lateDays,
          lateFee: data.lateFee,
          damageFee: data.damageFee,
          refundAmount: data.refundAmount,
          extraCharge: data.extraCharge,
        },
      }));
      setBanner({
        type: "ok",
        text: `Đã trả máy đơn #${data.rental.id}. Hoàn cọc: ${money(data.refundAmount)}, thu thêm: ${money(data.extraCharge)}.`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setReturnLoading(false);
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    if (reportLoading) return;
    setReportLoading(true);
    setBanner(null);
    try {
      const data = await fetchReturnReport(reportRange.from, reportRange.to);
      setReport(data);
    } catch (err) {
      setReport(null);
      setBanner({ type: "err", text: err.message });
    } finally {
      setReportLoading(false);
    }
  }

  return (
    <div className="container">
      <header className="page-header">
        <div>
          <h1>LensHub</h1>
          <div className="meta">Quản lý thuê thiết bị chụp ảnh · Ngày hệ thống: <strong>{today}</strong></div>
        </div>
      </header>

      {banner && (
        <div className={`banner ${banner.type}`} role="alert">
          <span>{banner.text}</span>
          <button type="button" className="banner-close" onClick={() => setBanner(null)} aria-label="Đóng thông báo">
            ×
          </button>
        </div>
      )}

      <div className="card">
        <h3>Tạo đơn thuê mới</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.deviceId} onChange={(e) => setForm({ ...form, deviceId: e.target.value })}>
            {devices.map((device) => (
              <option key={device.id} value={device.id}>
                {device.name} [{CATEGORY_LABELS[device.category] || device.category}] ({money(device.dailyRate)}/ngày)
              </option>
            ))}
          </select>
          <input
            placeholder="Tên khách hàng"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
            required
          />
          <span className="desktop-spacer" />
          <label className="field-label">
            Từ ngày
            <input
              type="date"
              value={form.startDate}
              onChange={(e) => setForm({ ...form, startDate: e.target.value })}
              required
            />
          </label>
          <label className="field-label">
            Đến ngày
            <input
              type="date"
              value={form.endDate}
              onChange={(e) => setForm({ ...form, endDate: e.target.value })}
              required
            />
          </label>
          <button type="submit" disabled={creating}>
            {creating ? "Đang tạo..." : "Tạo đơn"}
          </button>
        </form>
      </div>

      <div className="card">
        <div className="card-header">
          <h3>Danh sách đơn thuê ({rentals.length})</h3>
          {loadingList && <span className="muted">Đang tải...</span>}
        </div>
        <div className="filter-row">
          <select
            aria-label="Lọc trạng thái"
            value={filters.status}
            onChange={(e) => changeFilter("status", e.target.value)}
          >
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>

          <select
            aria-label="Lọc loại thiết bị"
            value={filters.category}
            onChange={(e) => changeFilter("category", e.target.value)}
          >
            <option value="">Tất cả loại thiết bị</option>
            <option value="CAMERA">Camera (CAMERA)</option>
            <option value="LENS">Ống kính (LENS)</option>
          </select>

          <label className="inline-label">
            Đang thuê vào ngày
            <input
              type="date"
              value={filters.date}
              onChange={(e) => changeFilter("date", e.target.value)}
            />
          </label>

          {(filters.status || filters.category || filters.date) && (
            <button type="button" className="secondary" onClick={resetFilters}>
              Xóa lọc
            </button>
          )}
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Thiết bị</th>
                <th>Khách</th>
                <th>Thời gian</th>
                <th>Tiền thuê</th>
                <th>Gia hạn</th>
                <th>Cọc</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {rentals.length === 0 ? (
                <tr>
                  <td colSpan="9" className="empty-cell">Không có đơn thuê phù hợp.</td>
                </tr>
              ) : (
                rentals.map((rental) => {
                  const isBusy = actionBusyId === rental.id;
                  const canPickUp = rental.status === "RESERVED";
                  const canExtend = rental.status === "RESERVED" || rental.status === "PICKED_UP";
                  const canReturn = rental.status === "PICKED_UP";
                  return (
                    <tr key={rental.id}>
                      <td>#{rental.id}</td>
                      <td>
                        <div><strong>{rental.device?.name}</strong></div>
                        <span className={`tag tag-${(rental.device?.category || "").toLowerCase()}`}>
                          {rental.device?.category}
                        </span>
                      </td>
                      <td>{rental.customerName}</td>
                      <td>
                        <div>{rental.startDate} → {rental.endDate}</div>
                        {rental.returnedDate && (
                          <div className="subtext">Trả: {rental.returnedDate}</div>
                        )}
                      </td>
                      <td>
                        <div>{money(rental.rentalFee + rental.extensionFee)}</div>
                        {rental.extensionFee > 0 && (
                          <div className="subtext">Gốc: {money(rental.rentalFee)} + GH: {money(rental.extensionFee)}</div>
                        )}
                      </td>
                      <td>{rental.extensionCount}/2</td>
                      <td>
                        <div>{money(rental.deposit)}</div>
                        {rental.status === "RETURNED" && (
                          <div className="subtext">
                            Hoàn: {money(rental.refundAmount)}
                            {rental.extraCharge > 0 ? ` · Thu thêm: ${money(rental.extraCharge)}` : ""}
                          </div>
                        )}
                      </td>
                      <td>
                        <span className={`badge badge-${(rental.status || "").toLowerCase()}`}>
                          {STATUS_LABELS[rental.status] || rental.status}
                        </span>
                      </td>
                      <td>
                        <div className="actions-cell">
                          {canPickUp && (
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => handlePickUp(rental)}
                            >
                              {isBusy ? "..." : "Nhận máy"}
                            </button>
                          )}
                          {canExtend && (
                            <button
                              type="button"
                              className="secondary"
                              disabled={isBusy}
                              onClick={() => openExtendModal(rental)}
                            >
                              Gia hạn
                            </button>
                          )}
                          {!canExtend && rental.extensionCount > 0 && (
                            <button
                              type="button"
                              className="secondary"
                              disabled={isBusy}
                              onClick={() => openExtendModal(rental)}
                            >
                              Lịch sử GH
                            </button>
                          )}
                          {canReturn && (
                            <button
                              type="button"
                              className="warn"
                              disabled={isBusy}
                              onClick={() => openReturnModal(rental)}
                            >
                              Trả máy
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {extendModal && (
        <div className="modal-backdrop" onClick={() => !extendLoading && setExtendModal(null)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h3>Gia hạn & Lịch sử gia hạn — Đơn #{extendModal.rental.id}</h3>
              <button
                type="button"
                className="secondary"
                disabled={extendLoading}
                onClick={() => setExtendModal(null)}
              >
                Đóng
              </button>
            </div>

            <div className="summary-grid">
              <div><span className="muted">Thiết bị:</span> <strong>{extendModal.rental.device?.name}</strong></div>
              <div><span className="muted">Khách:</span> <strong>{extendModal.rental.customerName}</strong></div>
              <div><span className="muted">Kỳ thuê hiện tại:</span> <strong>{extendModal.rental.startDate} → {extendModal.rental.endDate}</strong></div>
              <div><span className="muted">Số lần gia hạn:</span> <strong>{extendModal.rental.extensionCount} / 2</strong></div>
              <div><span className="muted">Tổng phí gia hạn:</span> <strong>{money(extendModal.rental.extensionFee)}</strong></div>
              <div><span className="muted">Đơn giá/ngày:</span> <strong>{money(extendModal.rental.device?.dailyRate)}</strong></div>
            </div>

            {(extendModal.rental.status === "RESERVED" || extendModal.rental.status === "PICKED_UP") && (
              <form className="modal-form" onSubmit={handleExtendSubmit}>
                <label className="field-label">
                  Ngày trả mới (tối đa +7 ngày/lần)
                  <input
                    type="date"
                    value={extendModal.newEndDate}
                    onChange={(e) => setExtendModal({ ...extendModal, newEndDate: e.target.value })}
                    required
                  />
                </label>
                <button type="submit" disabled={extendLoading}>
                  {extendLoading ? "Đang xử lý..." : "Xác nhận gia hạn"}
                </button>
              </form>
            )}

            {extendModal.lastFee !== null && (
              <div className="settlement-box">
                <strong>Phí gia hạn vừa tính:</strong> {money(extendModal.lastFee)}
              </div>
            )}

            <h4>Lịch sử gia hạn (từ cơ sở dữ liệu)</h4>
            {extendModal.history.length === 0 ? (
              <p className="muted">Chưa có lịch sử gia hạn nào cho đơn này.</p>
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Lần</th>
                      <th>Ngày trả cũ</th>
                      <th>Ngày trả mới</th>
                      <th>Số ngày thêm</th>
                      <th>Phí gia hạn</th>
                      <th>Ngày thực hiện</th>
                    </tr>
                  </thead>
                  <tbody>
                    {extendModal.history.map((item, idx) => (
                      <tr key={item.id || idx}>
                        <td>#{idx + 1}</td>
                        <td>{item.oldEndDate}</td>
                        <td>{item.newEndDate}</td>
                        <td>+{item.addedDays} ngày</td>
                        <td>{money(item.fee)}</td>
                        <td>{item.createdAt}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {returnModal && (
        <div className="modal-backdrop" onClick={() => !returnLoading && setReturnModal(null)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h3>Trả máy & Quyết toán — Đơn #{returnModal.rental.id}</h3>
              <button
                type="button"
                className="secondary"
                disabled={returnLoading}
                onClick={() => setReturnModal(null)}
              >
                Đóng
              </button>
            </div>

            <div className="summary-grid">
              <div><span className="muted">Thiết bị:</span> <strong>{returnModal.rental.device?.name}</strong></div>
              <div><span className="muted">Khách:</span> <strong>{returnModal.rental.customerName}</strong></div>
              <div><span className="muted">Kỳ thuê:</span> <strong>{returnModal.rental.startDate} → {returnModal.rental.endDate}</strong></div>
              <div><span className="muted">Tiền cọc:</span> <strong>{money(returnModal.rental.deposit)}</strong></div>
            </div>

            {!returnModal.settlement ? (
              <form className="modal-form" onSubmit={handleReturnSubmit}>
                <label className="field-label">
                  Phí hư hỏng (VND, mặc định 0)
                  <input
                    type="number"
                    min="0"
                    step="1"
                    value={returnModal.damageFee}
                    onChange={(e) => setReturnModal({ ...returnModal, damageFee: e.target.value })}
                  />
                </label>
                <button type="submit" className="warn" disabled={returnLoading}>
                  {returnLoading ? "Đang quyết toán..." : "Xác nhận trả máy"}
                </button>
              </form>
            ) : (
              <div className="settlement-box">
                <h4>Kết quả quyết toán</h4>
                <div className="summary-grid">
                  <div><span className="muted">Số ngày trễ:</span> <strong>{returnModal.settlement.lateDays} ngày</strong></div>
                  <div><span className="muted">Phí trễ (lateFee):</span> <strong>{money(returnModal.settlement.lateFee)}</strong></div>
                  <div><span className="muted">Phí hư hỏng (damageFee):</span> <strong>{money(returnModal.settlement.damageFee)}</strong></div>
                  <div><span className="muted">Hoàn cọc (refundAmount):</span> <strong className="text-ok">{money(returnModal.settlement.refundAmount)}</strong></div>
                  <div><span className="muted">Thu thêm (extraCharge):</span> <strong className="text-err">{money(returnModal.settlement.extraCharge)}</strong></div>
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      <div className="card">
        <h3>Báo cáo trả máy</h3>
        <form className="filter-row" onSubmit={handleLoadReport}>
          <label className="inline-label">
            Từ ngày
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
              required
            />
          </label>
          <label className="inline-label">
            Đến ngày
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
              required
            />
          </label>
          <button type="submit" disabled={reportLoading}>
            {reportLoading ? "Đang tải..." : "Xem báo cáo"}
          </button>
        </form>

        {report && (
          <div className="report-grid">
            <div className="stat-card">
              <div className="stat-label">Tổng đơn đã trả</div>
              <div className="stat-value">{report.totalReturned}</div>
            </div>
            <div className="stat-card">
              <div className="stat-label">Số đơn trả trễ</div>
              <div className="stat-value">{report.lateReturned}</div>
            </div>
            <div className="stat-card">
              <div className="stat-label">Tỷ lệ trả trễ</div>
              <div className="stat-value">{report.lateRate}%</div>
            </div>
            <div className="stat-card">
              <div className="stat-label">Tổng doanh thu</div>
              <div className="stat-value">{money(report.revenue)}</div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
