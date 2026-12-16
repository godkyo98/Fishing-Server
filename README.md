# KyoFishing  - Hệ Thống Câu Cá & Giải Đấu Chuyên Nghiệp

**KyoFishing** là bản mod **100% Server-side** dành cho **Minecraft 26.2 – 26.4+** (Fabric Loader, Mojang Mappings), được phát triển riêng cho hệ sinh thái **TEA Server**. Mod không yêu cầu người chơi cài đặt thêm mod ở client hay tải Server Resource Pack, tối ưu hóa cho trải nghiệm treo máy câu cá (`AFKFish`), kết nối trực tiếp với **Kyo Economy** và **Kyo Scoreboard**.

## 🌟 Tính Năng Nổi Bật

### 1. Tự Động Bán Cá & Lọc Rác Thông Minh (`Auto-Sell` & `Auto-Trash`)

* **Quy đổi tiền tệ trực tiếp:** Cá nằm trong bảng giá thu mua tự động chuyển đổi thành **Hào** (`1,000 Hào = 1 Xu`) và cộng thẳng vào ví **Kyo Economy** ngay khi giật cần.

* **Tiêu hủy rác chống lag:** Tự động hủy các vật phẩm rác câu cá (lá súng, bát, ủng da, thịt thối...) để tránh đầy túi đồ và giảm thực thể rơi vãi trên server. Đồ quý hiếm (sách phù phép, yên ngựa, cung...) và kinh nghiệm vẫn rơi bình thường.

* **Hiển thị Actionbar & Lưu vĩnh viễn:** Toàn bộ thông báo bán cá/hủy rác đẩy lên thanh **Actionbar** chống trôi khung chat; trạng thái bật Auto-Sell và danh sách lọc đồ cá nhân được lưu vĩnh viễn qua các phiên khởi động lại server.

* **GUI Lọc Đồ Cá Nhân (`/autosell gui`):** Giao diện rương 9x5 phân trang cho phép người chơi tự chọn món muốn tự động bán/hủy hoặc giữ lại rơi ra đất, kèm công tắc bật/tắt nhanh và nút *Chọn Tất Cả / Bỏ Chọn Tất Cả*.

### 2. Vòng Quay Nhân Phẩm Đa Tầng (`Jackpot Drops`)

* **Tương tác phù phép:** Mỗi cấp phù phép **May Mắn Của Biển Cả (`LUCK_OF_THE_SEA`)** cộng thêm **+2.0% tỷ lệ nổ hũ** và gia tăng tiền thưởng.

* **Lũy tiến theo cấp độ:** Tiền thưởng Jackpot nhân theo mốc cấp độ câu cá (`fishingLevel / 10`, có trần giới hạn chống lạm phát).

* **Vinh danh 8 bậc danh hiệu:** Từ `[Tân Thủ]` đến `[Chúa Tể]` (Lv.3000+) với hiệu ứng hạt, âm thanh riêng và phát loa toàn server (có ngưỡng cấp độ và hồi chiêu chống spam).

### 3. Hệ Thống Cấp Độ Vô Cực & Scoreboard

* Cấp độ câu cá không giới hạn trần, tính theo đường cong độ khó (`levelDifficultyDivisor`).

* Đồng bộ màu sắc động và cung cấp 2 biến Placeholder thời gian thực sang **Kyo Scoreboard**:

  * `%kyofishing:level%` — Cấp độ câu cá kèm mã màu theo mốc danh hiệu.

  * `%kyofishing:caught%` — Tổng số cá đã câu được.

### 4. Giải Đấu Câu Cá Tự Động (`BossBar Tournament`)

* **Ngẫu nhiên & Kịch tính:** Tự động mở định kỳ theo khung giờ ngẫu nhiên (`60–150 phút`), thời lượng ngẫu nhiên (`10–20 phút`), xoay vòng 2 thể thức (**Sát Thủ Săn Cá** & **Vua Nhân Phẩm**) và 3 quy mô giải thưởng (**Tiêu Chuẩn x1.0**, **Bội Thu x1.5**, **Hoàng Kim x2.0**).

* **BossBar đa ngôn ngữ:** Thanh `ServerBossEvent` hiển thị thể thức, người dẫn đầu Top 1 và đồng hồ đếm ngược, tự động trao thưởng Top 1–3 vào **Kyo Economy** khi kết thúc.

### 5. Đa Ngôn Ngữ Tự Động (`KyoLang` - Lang-First)

* Tự động nhận diện ngôn ngữ Client của từng người chơi (`vi_vn` và `en_us`) mà không cần Resource Pack.

* Tự động nâng cấp các câu mặc định cũ và dọn key thừa khi cập nhật mod nhưng vẫn giữ nguyên toàn bộ bản dịch Admin đã chỉnh sửa thủ công.

* Hỗ trợ thêm gói ngôn ngữ cộng đồng mới chỉ bằng cách thả file `<locale>.json` vào `config/kyofishing/lang/` và chạy `/kyofish reload`.

## 🖥️ Bảng Quản Trị Admin 3 Tab (`/kyofish config`)

Quản trị viên có thể cấu hình toàn bộ mod ngay trong game thông qua giao diện rương 9x6 mà không cần mở file JSON thủ công:

* **Tab 1 — Cá & Rác (`items.json`):**

  * **Kéo & Thả** vật phẩm từ túi đồ vào rương bằng **Chuột trái** để thêm vào bảng giá cá (`50 Hào` = `0.05 Xu`), **Chuột phải** để thêm vào danh sách rác tự hủy.

  * **Click trực tiếp** vào ô cá để tăng/giảm giá (`±10 Hào` hoặc `Shift ±100 Hào`), có bộ lọc danh mục và công tắc **Chế Độ Xóa** an toàn.

* **Tab 2 — Cài Đặt Chung (`settings.json`):** Chỉnh trực tiếp tỷ lệ nổ hũ Jackpot, tiền hũ tối thiểu/tối đa, trần hệ số nhân cấp độ, hệ số độ khó lên cấp và cấu hình phát loa.

* **Tab 3 — Giải Đấu (`tournament.json`):** Bật/tắt giải tự động, chỉnh khoảng thời gian chờ, thời lượng giải, số người online tối thiểu và mức thưởng Top 1–3.

## 🎮 Danh Sách Lệnh

### Lệnh Người Chơi

| Lệnh | Mô tả | 
| ----- | ----- | 
| `/autosell` | Bật / Tắt nhanh chế độ Tự Động Bán Cá & Lọc Rác | 
| `/autosell gui` *(hoặc `/kyofish gui`)* | Mở giao diện rương lọc vật phẩm muốn bán/hủy hoặc giữ lại | 
| `/kyofish top` | Xem bảng xếp hạng Top 10 cần thủ toàn server | 
| `/kyofish event` | Xem bảng xếp hạng giải đấu hiện tại hoặc thời gian dự kiến mở giải kế tiếp | 

### Lệnh Quản Trị (OP / Gamemaster)

| Lệnh | Mô tả | 
| ----- | ----- | 
| `/kyofish config` | Mở bảng điều khiển Admin 3 Tab (`items.json`, `settings.json`, `tournament.json`) | 
| `/kyofish reload` | Tải lại nóng toàn bộ cấu hình và các gói ngôn ngữ | 
| `/kyofish event start [phút] [fish|jackpot]` | Mở thủ công một giải đấu câu cá ngay lập tức | 
| `/kyofish event stop` | Kết thúc sớm giải đấu đang diễn ra và trao thưởng | 

## 📁 Cấu Trúc Thư Mục Cấu Hình

```
config/kyofishing/
├── settings.json      # Thông số Jackpot, đường cong cấp độ và chống spam phát loa
├── tournament.json    # Lịch mở giải ngẫu nhiên, thời lượng, số người tối thiểu và thưởng Top 1-3
├── items.json         # Bảng giá thu mua cá (fishPrices) và danh sách rác tự hủy (trashItems)
└── lang/
    ├── vi_vn.json     # Gói ngôn ngữ Tiếng Việt mặc định
    └── en_us.json     # Gói ngôn ngữ Tiếng Anh mặc định

```

## 🛠️ Thông Số Kỹ Thuật & Cài Đặt

* **Nền tảng:** Minecraft 26.2 – 26.4+ (Fabric Server, Mojang Mappings).

* **Thư viện phụ thuộc:** Fabric API, **SGUI (`eu.pb4:sgui`)**, **Placeholder API (`eu.pb4:placeholder-api`)** và **Kyo Economy**.

* **Lưu trữ dữ liệu:** Sử dụng `SavedData` + `Codec` (`optionalFieldOf`) chống lỗi hỏng file lưu trữ khi nâng cấp phiên bản.

### Hướng dẫn cài đặt

1. Đảm bảo máy chủ chạy **Fabric Loader** kèm **Fabric API**, **SGUI**, **Placeholder API** và **Kyo Economy**.

2. Chép file `kyofishing-*.jar` vào thư mục `/mods` của máy chủ.

3. Khởi động lại server để hệ thống tự động khởi tạo thư mục `config/kyofishing/`.

4. Dùng lệnh `/kyofish config` trong game để tinh chỉnh bảng giá, thông số Jackpot và giải đấu theo nhu cầu của server.

*Developed with ❤️ for **TEA Server***