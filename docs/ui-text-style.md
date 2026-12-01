# 界面文字规范

适用于界面上的全部文字：`values/`、`values-en/`、`values-ms/`、`values-ar/` 的 strings.xml，以及关于页（strings_about.xml）。
新写或修改任何界面文字之前，先查 §10 术语表；表里没有的概念，按本规范的语体和句式写，再补进表里。

---

## 1. 语体

目标是车机系统设置的口吻（参照极氪 OS、Android / iOS 系统设置）：简短、陈述、用标准术语、不带情绪。
但不是公文：不用「予以」「进行」「之」「该功能将会」，能用短句就不用长句。

1. **陈述句，省略主语。** 不用「你」；确实需要人称时用「您」。关于页车主自己的口吻（致谢）不在此列。
2. **不用口语助词和填充词：** 句末「了」、吧、呢、就（「就接着录」）、一下、那个、自己、照旧、再来、实打实地。
3. **不用比喻和内部行话：** 封口、拉回来、搬、抄、拿走、占着、黑匣子、槽位、lane；「合成流」只在技术处出现（视频流配置、诊断、开发者选项）。
4. **不加旁白。** 一条说明只回答三件事：做什么、什么条件、有什么后果。原因最多一句；不用「——」接补充。
5. **写准。** 数字、条件、例外照实写（「熄屏 10 秒后停止录制」，不写「熄屏后停止」）。界面文字必须与实际行为一致：功能改了，引用它的文字一起改。
6. **术语只用 §10 里的那一个。**

| 口语 | 规范 | | 口语 | 规范 |
|---|---|---|---|---|
| 睡 / 醒 / 不让车机睡 | 休眠 / 唤醒 / 阻止休眠 | | 那一路 / 这一路 / 换一路 | 该路 / 此路画面 / 切换画面 |
| 打不开 / 放不出来 | 无法打开 / 无法播放 | | 这一刻 / 那一刻 | 此时 / 当前时刻 |
| 写不进 / 读不到 | 无法写入 / 无法读取 | | 关掉 / 关上 / 开着 | 关闭 / 开启 |
| 拿走了 / 占着 | 占用 | | 锁上 | 锁定 |
| 搬 / 搬过去 | 移动 / 转存 | | 抄（参数） | 沿用 |
| 修不了 / 好了 | 无法修复 / 已完成 | | 差一点点 | 略有偏差 |
| 没能 / 没拍到 | 未能 / 拍照失败 | | 还是没能 | 仍未 |
| 看不懂（响应） | 无法解析 | | 建不了 | 无法创建 |
| 不见了 | 找不到 / 已丢失 | | 密码不对 | 密码错误 |
| 人停的 | 手动停止的 | | 盖过 | 覆盖 |
| 先……再来 | 请先……后重试 | | 划（左右划） | 滑动（左右滑动） |
| 点一下 / 再点一次 | 点击 / 再次点击 | | 平常 / 跟着闪 | 正常 / 随闪烁 |

---

## 2. 各类文字的句式

| 类型 | 中文句式 | 示例 |
|---|---|---|
| 分区 / 页面标题 | 名词，2–6 字；页面标题与入口同名 | 存储、录像回放 |
| 设置项标题 | 功能名（名词短语），动作行用动宾短语；开关标题写功能，不写「开启 X」；尽量 ≤ 10 字；不带标点 | 锁定影像、重置窗口与画面、编辑视频流配置 |
| 试验性功能 | 名称旁边一个标签「试验性」（4.0 起，项目所有者 2026-11-12）；名称里不再写「（试验性）」 | 车辆状态 + 标签「试验性」 |
| 设置项说明 | 写开启时的效果，动词开头；依赖写「需开启『X』」；关闭的后果写「关闭后，……」；需重启写在句末「重启应用后生效」；最多两句 | 在环视录像画面下方附加一栏车辆信号 |
| 状态 / 值 | 「名称：值」；值用「已开启 / 未开启 / 读取中… / 无法读取」 | 哨兵模式：已开启 |
| 值标签 | 1–3 字的状态词，不用「着」 | 开 / 关、有人 / 无人 |
| Toast · 成功 | 已 + 动词 + 对象 | 已锁定 3 个文件 |
| Toast · 失败 | 「无法 + 动作」或「X 失败：原因」；需要用户做事再接「，请重试」/「，请先……」 | 无法开始录制，请重试 |
| Toast · 进行中 | 正在 + 动词 + 「…」 | 正在扫描录像… |
| 对话框标题 | 确认类用问句；告知类用名词短语 | 删除所选录像？ / 未检测到 U 盘 |
| 对话框正文 | 先说后果，再说要做什么；1–3 句；每句以「。」结尾 | 删除后无法恢复。 |
| 按钮 | 动词或动宾，2–6 字；破坏性操作的确认按钮复述动作（删除、关闭），不用「确定」；纯告知用「知道了」；取消用「取消」 | 仍然录制、下载并安装 |
| 通知 | 标题写状态，正文写可做的动作 | 正在录制 / 点击返回应用 |
| 无障碍描述 | 按钮的作用，动宾短语 | 返回主界面 |
| 空状态 / 占位 | 暂无 + 对象；未 + 动词 | 暂无照片、未检测到 U 盘 |

---

## 3. 标点

**只有一句话的不加句末「。」；出现两句及以上的，每一句都以「。」结尾，包括最后一句。** 对话框正文永远是完整句子，以「。」结尾。

- 标题、按钮、标签、值：不加句末标点。
- 用「；」连接的并列分句算一句。句内停顿用「，」。
- 中文用全角标点：，。：；？！（）「」，嵌套引号用『』。英文、数字、路径内部用半角。
- 「」只用来引用界面上的名称（设置项、按钮、页面）和界面上显示的值；不用 “ ”。
- 省略号用一个「…」（U+2026），只表示进行中；不用「...」「……」。
- 不用破折号「——」（关于页车主的致谢除外）。
- 「：」用于「名称：值」「X 失败：原因」，冒号后不加空格。
- 「 · 」（两侧各一个空格）只用在紧凑的状态行里分隔数值（「3 段 · 1.2 GB」）；「 / 」用于并列选项（「开始 / 停止录制」）。
- 问号只用于确认类对话框标题；不用感叹号。

**英文**：单句片段不加句号，多句时每句都加；「，请重试」对应「. Try again」，整条按一句处理，末尾不加句号（Can't start recording. Try again）。不用 em dash，改用句号或冒号；界面名称不加引号；单引号在资源里写 `\'`。
**马来文**：同英文（「. Cuba lagi」同上）。
**阿拉伯文**：同英文（「. يُرجى إعادة المحاولة」同上）；逗号、分号、问号用 ، ؛ ؟（§7）。

---

## 4. 数字与单位

- 一律阿拉伯数字（「最多 10 位」，不写「十位」）。所有语言都写 0–9，以后加的阿拉伯语也一样，不写 ٠–٩（项目所有者 2026-11-18）。
- 中文与英文、数字之间加一个半角空格：U 盘、GPU 逐像素、Beta 版、第 3 段。品牌型号照官方写法「极氪7X」。「」和括号的内侧不加空格。
- 数字与单位之间加空格：10 秒、3 分钟、1.5 GB、20 fps；百分号、度数、乘号不加：80%、140°、1280×800（用「×」，不用字母 x）。
- 中文界面用中文时间单位（秒、分钟、小时）；存储和码率用 GB / MB / Mbps；帧率用 fps。英文只在紧凑标签里用 s / min / h，句子里写全 seconds / minutes / hours。
- 量词：个文件、张照片、组照片、段（片段）、路（摄像头）、项（多选计数）。
- 英文复数用 Android `<plurals>`，不写 clip(s)、file(s)。

---

## 5. 引用其他设置和界面元素

- 路径从「设置」写起，整条放进一对「」，→ 两侧各一个半角空格：「设置 → 存储 → 存储位置」。
- 单个元素：点击「开始录制」。
- 名称与界面标题逐字一致；可以省略的只有两种：双语标题的另一半（「语言 / Language」引用为「语言」）、选项名后面括号里的解释（「宽视野（地平线弯曲）」引用为「宽视野」）。名称旁的「试验性」标签不是名称的一部分，引用时不带。
- 不写「在设置里」而不给路径。
- 改名时必须搜一遍引用它的文字，包括其他字符串、代码注释和文档，一起改。
- 英文、马来文不加引号，名称与界面一致：Settings → Storage → Storage location；Tap Start recording；Tetapan → Storan → Lokasi storan。
- 阿拉伯文同样不加引号，层级之间用「 ← 」（指向阅读方向）：الإعدادات ← التخزين ← موقع التخزين。
- 关于页没有马来文、阿拉伯文，这两种界面显示英文；它们的文字引用关于页里的条目时写英文名（如 Safety notice）。

---

## 6. 固定说法

| 中文 | English | Bahasa Melayu | العربية |
|---|---|---|---|
| 重启应用后生效 | Takes effect after restarting the app | Berkuat kuasa selepas apl dimulakan semula | يسري بعد إعادة تشغيل التطبيق |
| 请重试 | Try again | Cuba lagi | يُرجى إعادة المحاولة |
| 无法（动作） | Can't (action) | Tidak dapat (…) | تعذّر (…)，如 تعذّر بدء التسجيل |
| （X）失败：（原因） | (X) failed: (reason) | (X) gagal: (sebab) | فشل (X): (السبب) |
| 正在（动作）… | (Action)ing… | (kata kerja me- / ber-)…，如 Mengimbas… | جارٍ (…)…，如 جارٍ الفحص… |
| 已开启 / 已关闭 | On / Off | Dihidupkan / Dimatikan | تشغيل / إيقاف |
| 需开启「X」 | Requires X | Memerlukan X | يتطلب تشغيل X |
| 关闭后，…… | When off, … | Jika dimatikan, … | عند الإيقاف، … |
| 需开启开发者选项 | Requires developer options | Memerlukan pilihan pembangun | يتطلب تشغيل خيارات المطوّرين |
| 未检测到 U 盘 | No USB drive found | Tiada pemacu USB ditemui | لم يتم اكتشاف محرك أقراص USB |
| 暂无（对象） | No (objects) yet | Belum ada (…) | لا توجد (…) بعد |
| 删除后无法恢复。 | This can't be undone. | Tindakan ini tidak boleh dibatalkan. | لا يمكن التراجع عن هذا الإجراء. |
| 原因：无网络连接 / 连接超时 / 存储空间不足 / 文件不存在 | no network connection / connection timed out / not enough storage space / file not found | tiada sambungan rangkaian / sambungan tamat masa / ruang storan tidak cukup / fail tidak ditemui | لا يوجد اتصال بالشبكة / انتهت مهلة الاتصال / مساحة التخزين غير كافية / الملف غير موجود |

失败提示不显示异常的原文（英文类名、`null`）：能归到上面几种原因的就写原因，归不进去的只写「无法……」，异常本身只进日志。

英文用缩写 can't / couldn't / isn't，不写 cannot / could not。

---

## 7. 英文、马来文与阿拉伯文

**英文**
- 平实、简短的界面英文；句首大写，其余小写（sentence case）。
- 功能名当专名，句中也大写首字母：Super mirror、Lock footage、Sentry Mode、Driving info bar。
- 说明用第三人称动词开头（Shows…、Adds…、Keeps…）；避免 you，确需时可用。
- 车机 = head unit，不写 car。
- 和中文说同一件事：可以比中文短，但不能少条件，也不能多出中文没有的信息。

**马来文**
- 与中文同一张术语表；开关用 hidupkan / matikan，窗口和页面用 buka / tutup；回放用 main semula；环视用 sekeliling；车机用 unit kepala。
- 不留未翻译的英文词；例外：贴边标签 Super mirror（各种语言都用英文，有意为之）、Auto hold 这类车上本来就印着英文的标识。

**阿拉伯文**
- 现代标准阿拉伯语，车机、手机系统设置的口吻：简短、中性；不用埃及口语（مش、عشان、فلاشة、الفلاشر），也不用公文腔（قام بـ、من قِبل；写 تلقائيًا，不写 بشكل تلقائي）。
- 与中文同一张术语表：开关用 تشغيل / إيقاف，值也写 تشغيل / إيقاف（动名词，不随名称变阴阳性）；窗口、页面、文件用 فتح / إغلاق；车机用 نظام المعلومات والترفيه；环视用 الرؤية المحيطة；U 盘用 محرك أقراص USB；主界面用 الواجهة الرئيسية（الشاشة الرئيسية 是安卓桌面）；回放没有对应的一个词，写页名 الفيديوهات / الصور，播放写 تشغيل。
- 说明用第三人称、阳性现在时动词开头（يعرض…、يضيف…），不称呼用户；「你」的从句改成动名词（离车后 → بعد مغادرة السيارة）。要用户做事：Toast、对话框正文用「يُرجى + 动名词」（يُرجى إعادة المحاولة）；操作提示、步骤、通知正文用阳性单数命令式（انقر للعودة إلى التطبيق）。
- 按钮用动名词，不用命令式：حفظ、حذف、إلغاء；破坏性操作的确认按钮复述动作（حذف、إيقاف）；纯告知 حسنًا，确定 موافق。确认类对话框标题：动名词 + ؟（حذف الصور المحددة؟），不写 هل تريد…؟。
- Toast：成功 تم + 动名词（تم قفل 3 ملفات）；失败 تعذّر + 动名词，或 فشل X: السبب；进行中 جارٍ + 动名词…（جارٍ فحص التسجيلات…）。
- 标点：逗号 ،、分号 ؛、问号 ؟，句号、冒号用 . 和 :（冒号后空一格）。句末规则同英文：单句片段不加句号，多句每句都加；「تعذّر بدء التسجيل. يُرجى إعادة المحاولة」整条按一句，末尾不加。省略号只用 …；不用破折号、感叹号。界面名称不加引号；英文用 “ ” 括起的占位符值写成 « »。
- 数字一律 0–9（不写 ٠–٩），小数点「.」，百分号 %（不用 ٪）。数字与单位之间空一格：10 ثوانٍ、1.5 GB、20 fps；GB / MB / Mbps / fps / px / dp 照写；紧凑标签里的 s / min / h 写 ث / د / س。
- 写死的数字照语法配名词：3–10 用复数（3 دقائق），11–99 用单数宾格（15 ثانية），1、2 写单数 / 双数（دقيقتان）。非复数条目里的变量数字，改成名词不用变格的写法：先名词后数字（الكاميرات: %1$d）、「%1$d من + 复数」，或不变的单位（%1$d د）。
- 复数六种都写：zero / one / two 可以不写数字（ملف واحد、ملفان），few（3–10）%d ملفات，many（11–99）%d ملفًا，other %d ملف；other 的占位符与中文一致，其他条不能多出占位符。
- 路径从 الإعدادات 写起，层级之间用「 ← 」（指向阅读方向），不加引号：الإعدادات ← التخزين ← موقع التخزين；英文里别的 →（步骤、映射）也写 ←。名称照标题原样，带 ال；介词 ل 不连写在名称前（会吞掉 alif），改用 إلى / في / من。
- 关于页不翻译，阿拉伯文界面显示英文关于页；引用关于页里的条目写英文名：انقر على Safety notice。
- 照写拉丁字母：Zeekr、Zeekr 7X、Zeekr Shortcut、HUD、USB、Type-C、NVMe、GitHub、JPEG、H.264/H.265、ntfy、Telegram、Wi‑Fi；贴边标签 Super mirror；车上印着英文的标识（Auto hold）。语言列表里写 العربية。
- 文字方向：按逻辑顺序写。字符串尽量不以拉丁字母或占位符开头，非这样不可时最前面加 U+200F（RLM）；以数字开头的尺寸、范围（1280×800、%1$d×%2$d、0–1）前加 U+200E（LRM），否则显示成 800×1280。
- 拼写用标准书面语（ى / ي、ة / ه 分清）；不标全部元音，只保留术语表写定的叠音符号和鼻音符号（تعذّر、جارٍ、المطوّرين、أولًا）。

---

## 8. 改写示例

| 改写前 | 改写后 |
|---|---|
| 保活 / 被杀了、车机重启了，尽量把自己拉回来。关掉就不回来了 | 开机自启动 / 保持应用在后台运行。车机重启或应用被系统关闭后自动重新启动，并恢复已开启的超级镜子、盲区画面、悬浮按钮和自动录制。关闭后不再自动启动。 |
| 熄屏录制 / 熄屏时在录像，就接着录，并且不让车机睡，最长按下面设的时长 | 熄屏录制（阻止休眠） / 熄屏时若正在录制，继续录制并阻止车机休眠，最长为下方设定的时长 |
| 熄屏后不让车机睡，最多（小时） | 阻止休眠时长上限（小时） |
| 录像被打断：%1$s。等环视画面恢复后自动继续 | 录制中断：%1$s，正在自动恢复…（2.11 起接回不等环视，后半句跟着改；当时改成的是「环视画面正常后自动恢复录制。」） |
| 相机被别的程序拿走了 | 摄像头被占用 |
| 这一刻没有这一路的录像 / 这一段放不出来 | 该路此时无录像 / 此片段无法播放 |
| 把这份配置改回新建时的样子，你在这里改的会丢掉。 | 将此配置恢复为默认值，此处的修改将丢失。 |
| 保存完成前请不要关闭本窗口 —— 关掉就断开了 | 保存完成前请勿关闭此窗口，关闭后连接将断开 |
| 用相机自己的 JPEG 输出拍照，尺寸取相机最大；关掉则是抓预览画面，分辨率跟着预览走。改完需重启应用 | 使用摄像头的 JPEG 输出，按最大尺寸拍照；关闭后从预览画面截取，分辨率与预览相同。重启应用后生效。 |
| 看不懂 GitHub 的响应 / 密码不对 | 无法解析 GitHub 的响应 / 密码错误 |

英文：
- Brings the app back after it is killed or the car restarts. Off: it stays gone → Keeps the app running in the background and restarts it after it is closed or the head unit restarts. When off, it isn't restarted.
- Keep the car awake for up to (hours) → Keep awake for up to (hours)
- Could not start recording — try again → Can't start recording. Try again

---

## 9. 车主定过的名称与文字（不改）

- 功能名：超级镜子 / Super mirror（2026-10-16 由「超级后视镜」改名，英文、马来文不变；「电子后视镜」只作解释）；锁定影像 / Lock footage；熄屏持续录制；行驶信息条；车辆状态（试验性）；车辆信号（试验性）（2026-10-23 由「系统信息（试验性）」改名）；鱼眼校正按钮的英文 Straighten；按钮透明度；关于与致谢。
- 文字：record_screen_off_continue（2026-10-12 批准「熄屏后继续录制环视」）/ _stop；dlg_footage_lock_off_msg；set_footage_lock_*；msg_storage_locked_*；关于页的致谢与来源（about_thanks_*、about_credits_*）。
- 2026-10-13 批准（2.11.2，熄屏 v3）：record_screen_off_pause「熄屏暂停，亮屏后恢复」（原来是「…唤醒后恢复」）；set_screen_off_keep_summary「熄屏后只录制环视，亮屏后前后座舱恢复录制。未开启哨兵模式时，车机休眠期间录制暂停，唤醒后自动恢复。关闭本项，熄屏后停止录制。」；set_screen_off_summary（开发者「熄屏录制（阻止休眠）」）「熄屏时若正在录制，继续录制环视并阻止车机休眠，最长为下方设定的时长」；vi_screen_power_event「中控屏」和它的值 vi_v_screen_off / _on（熄屏 / 亮屏）。
- record_screen_off_needs_sentry（「熄屏续录需开启哨兵模式」）2.11.2 删了：熄屏那一下接着录不再要哨兵模式；车机休眠时也接着录（哨兵模式开着等）才写 record_screen_off_continue，休眠时会停的写 record_screen_off_pause（项目所有者 2026-10-13 定，不另加句子）。
- set_screen_off_keep_summary 不写「黑满 30 秒再放」（2.11.3）：项目所有者 2026-10-13 定 —— 那 30 秒是为了软件稳定性，不是功能；说明以简单易懂为主，照原文「熄屏后只录制环视，亮屏后前后座舱恢复录制。…」。
- 2026-10-16 批准（2.12.0，PR #17 超级镜子方向标签）：set_rearview_camera_label_title「方向标签」/ Direction label / Label arah；set_rearview_camera_label_summary「在窗口左上角显示当前画面的方向」；set_rearview_reset_summary 加上「方向标签」。
- 2026-10-16 批准（关于页「开源与来源」，代码贡献）：about_credits_contributors「这些朋友为本应用贡献了代码：• wysie（GitHub）—— 大量设计以及代码。• FerixzTanz（GitHub）—— 打转向灯时显示侧方摄像头画面的最初代码和实车研究。」；英文 These friends contributed code: • wysie (GitHub) — a great deal of design and code. • FerixzTanz (GitHub) — the original code and on-car research for showing the side camera when the turn signal is on.
- 2026-10-17 批准（PR #41 盲区画面）：功能名 set_side_view_title「盲区画面」/ Blind spot view / Paparan titik buta；
  set_side_view_summary「打转向灯时在屏幕该侧显示侧方摄像头画面，转向灯关闭 1 秒后消失；倒挡或原厂画面显示时不显示。挂 D 挡时环视保持开启。」；
  set_side_view_min_speed_title「最低车速」、_summary「低于此车速时不显示；0 为不限」；side_view_close（关闭按钮的无障碍描述）「关闭盲区画面」；
  msg_side_view_unavailable「无法显示盲区画面」；开发者选项 dev_side_view_back / _up / _fov 的标题「盲区画面朝后角度」「盲区画面朝外角度」「盲区画面视野角度」和说明；
  列举悬浮窗功能处加上「盲区画面」的 set_auto_start_summary、dev_perm_overlay_why。
- 2026-10-19 批准（PR #61 悬浮按钮「锁定当前录像」）：选项 floating_action_lock_footage「锁定当前录像」/ Lock the current recording / Kunci rakaman semasa；
  锁上时 msg_footage_locked_around「已锁定前后 10 秒所在的录像片段」/ Locked the clips covering 10 seconds before and after /
  Klip yang meliputi 10 saat sebelum dan selepas telah dikunci；「锁定影像」关着时 msg_footage_lock_needs_setting
  「无法锁定，请先开启「设置 → 存储 → 锁定影像」」/ Can't lock. Turn on Settings → Storage → Lock footage first /
  Tidak dapat mengunci. Hidupkan Tetapan → Storan → Kunci rakaman dahulu。没在录时沿用 msg_footage_nothing_here「当前时刻无可锁定的录像」。
- 2026-10-19 批准（PR #38 下载更新时校验安装包）：upd_err_integrity，下载更新时安装包的 sha256 或大小与 GitHub 给的对不上、或 GitHub 没给 sha256，显示为「下载失败：安装包校验未通过，已中止」；English「Download failed: installer file failed verification, aborted」；Bahasa Melayu「Muat turun gagal: fail pemasang gagal pengesahan, dibatalkan」。
- 2026-10-19 批准（设置页分组）：组名 set_group_stream「视频流」、_auto_record「自动录制」、_photo「拍照」、_stamps「水印」、
  _cleanup「自动清理」、_views「切换画面」、_window「窗口」、_behavior「行为」、_appearance「外观」、_position「位置」、
  _main_screen「主界面」、_cameras「摄像头」、_files「文件维护」；另有几组直接用同名设置项的文字（存储位置、锁定影像、行驶信息条、
  鱼眼校正、盲区画面、录制）。英文、马来文照术语表。
- 2026-10-19 批准（超级镜子切换范围，取代「只显示前后视」开关）：set_rearview_views_title「切换范围」/ Views / Paparan；
  三档 opt_views_four「四向」/ All four / Empat arah、opt_views_front_rear「前后」/ Front and rear / Depan dan belakang、
  opt_views_rear_cabin「后视 + 后座舱」/ Rear + rear cabin / Belakang + kabin belakang；后座舱的方向标签沿用 slot_cabin_rear「后座舱」；
  set_rearview_reset_summary 里「只显示前后视」换成「切换范围」。
- 2026-10-20 批准（超级镜子说明跟上后座舱）：set_rearview_summary「悬浮显示环视中的任一路画面或后座舱画面；后视和后座舱画面左右镜像，与车内后视镜一致」；
  Shows any surround camera or the rear cabin in a floating window; the rear view and the rear cabin are mirrored left to right, like the interior mirror；
  Menunjukkan mana-mana kamera sekeliling atau kabin belakang dalam tetingkap terapung; paparan belakang dan kabin belakang dicerminkan kiri-kanan, seperti cermin pandang belakang dalaman。
- 2026-10-20 批准：set_rearview_button_mode_summary「点击上、下、左、右区域分别切换到前、后、左、右画面；「切换范围」为「前后」或「后视 + 后座舱」时只分上下两半，下半为后视」；
  …; with Views set to Front and rear or Rear + rear cabin, only the top and bottom halves are used, with the rear view at the bottom；
  …; jika Paparan ialah Depan dan belakang atau Belakang + kabin belakang, hanya separuh atas dan bawah digunakan, dengan paparan belakang di bawah。
- 2026-10-20 批准（导出、导入设置）：set_settings_export_title「导出设置」/ Export settings / Eksport tetapan；
  set_settings_export_summary「将当前设置保存为文件，与诊断报告存放在同一文件夹」；set_settings_import_title「导入设置」/ Import settings / Import tetapan；
  set_settings_import_summary「从导出的设置文件恢复全部设置；只能导入 %1$d.x 版本导出的文件」；settings_exported「已导出到：\n%1$s」；
  settings_export_failed「无法导出设置」、settings_export_failed_reason「导出设置失败：%1$s」；settings_pick_title「选择设置文件」；
  settings_file_label「%1$s · 版本 %2$s」；settings_none_title「未找到设置文件」、settings_none_msg「导入时从此文件夹读取导出的设置文件：%1$s。」；
  settings_import_refused_title「无法导入」、settings_other_version_msg「此文件由版本 %1$s 导出。只能导入 %2$d.x 版本导出的设置文件。」；
  settings_unreadable「无法读取此设置文件」；settings_import_confirm_title「导入设置？」、settings_import_confirm_msg「当前设置将被覆盖。导入后应用将退出，重新打开后生效。」；
  settings_import_action「导入并退出」；settings_import_failed「无法导入设置」；settings_imported_reopen「已导入设置，重新打开应用后生效」。英文、马来文见 strings.xml。
- 2026-10-20（主界面预览停画遮盖，车主定「文字提示只显示一个」）：preview_paused「画面已停止」/ Picture stopped / Gambar terhenti，
  沿用已批准的 mirror_paused_tap 前半句（主界面点一下不是「恢复」，不带后半句）。
- 2026-10-20 批准（关于页「开源与来源」，着重感谢 FerixzTanz 的参数调整）：about_credits_contributors 里 FerixzTanz 那一条改为「• FerixzTanz（GitHub）—— 盲区画面的最初代码和实车研究。盲区画面默认的角度和窗口大小，是他在自己的 7X 上实车调出来的，非常感谢他细致的参数调整。」；
  English「• FerixzTanz (GitHub) — the original code and on-car research for Blind spot view. Its default angles and window size are the ones he tuned on his own 7X. Many thanks for his careful parameter tuning.」（关于页只有中英两份）。
- 2026-10-21 定名（模拟声浪的声音风格，不用车型名、商标）：dev_drive_sound_style_american「美式 V8」/ American V8 / V8 Amerika（默认，
  机械增压交叉平面 V8）；dev_drive_sound_style_prototype「试制 V8」/ Prototype V8 / V8 prototaip（第一版）。车主写的是「美式V8」，
  按 §4 中文与英文、数字之间加空格，和「试制 V8」一致；英文、马来文照译。
- 2026-10-21 批准（模拟声浪）：第三种声音风格 dev_drive_sound_style_jet「超音速」/ Supersonic jet / Jet supersonik（喷气机取向，不用车型名）；
  听感 dev_drive_sound_view_title「听感」/ Listening position / Kedudukan mendengar，连同两档 dev_drive_sound_view_outside「车外」/ Outside /
  Di luar（默认）、dev_drive_sound_view_cabin「车内」/ In the cabin / Dalam kabin。
- 2026-10-22 批准（模拟声浪的变速箱，模拟换挡照参考车的两种变速箱，不用车型名）：dev_drive_sound_gearbox_title「变速箱」/ Gearbox /
  Kotak gear，两档 dev_drive_sound_gearbox_auto8「8 速自动」/ 8-speed automatic / Automatik 8 kelajuan（默认）、
  dev_drive_sound_gearbox_manual6「6 速手动」/ 6-speed manual / Manual 6 kelajuan（按 §4 数字与中文之间加空格）。
- 2026-10-23 批准（模拟声浪）：第四种声音风格 dev_drive_sound_style_jet_old「超音速（旧版）」/ Supersonic jet (old version) /
  Jet supersonik (versi lama)（2026-10-22 的那版超音速，留着和新的装车对比；车主叫它「supersonic-old」）。
- 2026-10-23 批准（模拟声浪，照参考车另外两种主题仿制，不用车型名）：第五种声音风格 dev_drive_sound_style_turbo4「涡轮四缸」/
  Turbo four / Empat silinder turbo（参考车模仿汽油机的那一种：涡轮增压直列四缸）；第六种 dev_drive_sound_style_electric
  「电动概念车」/ Electric concept car / Kereta konsep elektrik（车主说的「电动概念车声」那一种）。
- 2026-10-21 批准（开发者选项「录制声音（试验）」，2026-10-20 车主定先做框架、上车比来源）：dev_footage_audio_title「录制声音（试验）」/
  Record sound (experimental) / Rakam bunyi (percubaan)；dev_footage_audio_summary「环视录像带上一路车内麦克风的声音，打开时请求录音权限。
  录制模式为 MediaRecorder 时不带声音。麦克风的位置、熄屏和后台时能不能录到，还在实车测试」；dev_footage_audio_source_title「麦克风来源」，
  两档 dev_footage_audio_source_raw「原始（VOICE_RECOGNITION，不经处理，声音小）」、dev_footage_audio_source_call「通话（VOICE_COMMUNICATION，经降噪和回声消除）」；
  没给权限时 msg_footage_audio_no_permission「没有录音权限，录制声音没有打开」；权限设置页 dev_perm_microphone「麦克风权限」、
  dev_perm_microphone_why「开发者选项「录制声音」要用」（录制声音开着时才列）。英文、马来文见 strings.xml。
- 2026-10-21 批准（系统信息「驾驶模式」，Lab 2026-10-20 车上对过值）：vi_drive_mode「驾驶模式」/ Drive mode / Mod pemanduan；
  三个值照车机界面的叫法：vi_v_drive_comfort「舒适」/ Comfort / Selesa，vi_v_drive_standard「标准」/ Standard / Standard，
  vi_v_drive_sport「运动」/ Sport / Sukan；雪地 vi_v_drive_snow「雪地」/ Snow / Salji（车上还没见过这个值）。没对上的值照原样写号码（同灯光开关）。
- 2026-10-21 批准（开发者选项「模拟声浪（试验）」，车主定先只做车内、只做运动模式）：分组 dev_drive_sound_group「模拟声浪」/ Drive sound /
  Bunyi pemanduan；开关 dev_drive_sound_title「模拟声浪（试验）」/ Simulated drive sound (experimental) / Bunyi pemanduan simulasi (percubaan)；
  dev_drive_sound_summary「运动模式下按油门、车速和加减速合成发动机声，从车内喇叭播放并跟随媒体音量。停车时切换到运动模式会先播放启动声；
  倒挡时音量降低 6 dB」；dev_drive_sound_volume_title「声浪音量」（选项直接写 dB 数：−18 / −12 / −6 / 0 dB）；
  dev_drive_sound_rpm_title「转速变化方式」，两档 dev_drive_sound_rpm_continuous「连续」、dev_drive_sound_rpm_shifts「模拟换挡」；
  悬浮按钮动作 floating_action_toggle_drive_sound「开启 / 关闭模拟声浪」，按下后 msg_drive_sound_on「已开启模拟声浪」/
  msg_drive_sound_off「已关闭模拟声浪」（开发者选项关着时沿用 msg_dev_only）。英文、马来文见 strings.xml。
- 2026-10-21 批准（系统信息「动力流」，Lab 手册「一」观察一致，模拟声浪要用）：vi_power_flow「动力流」/ Power flow / Aliran kuasa；
  四个值 vi_v_power_drive「驱动」/ Drive / Pacuan，vi_v_power_regen「回收」/ Regen / Jana semula，vi_v_power_idle「空闲」/ Idle / Melahu，
  vi_v_power_not_ready「未就绪」/ Not ready / Belum sedia。没对上的值照原样写号码。

- 2026-10-22 批准（盲区画面投 HUD，2026-10-21 车主定直接用 FerixzTanz 的做法和设置）：显示位置 set_side_view_target_title「显示位置」/ Show on / Papar pada，
  三档 opt_side_view_target_center「中控屏」/ Center screen / Skrin tengah、opt_side_view_target_hud「HUD」、
  opt_side_view_target_both「中控屏和 HUD」/ Center screen and HUD / Skrin tengah dan HUD；分组 set_group_side_view_hud「HUD 画面」/ HUD picture / Gambar HUD；
  set_hud_mirror_title「左右翻转」、_summary「左右翻转画面，方向与车外后视镜一致」；set_hud_height_title「画面高度」、_summary「占 HUD 高度的百分比；宽度由「画面形状」决定」；
  set_hud_shape_title「画面形状」、_summary「宽与高之比的百分比；100 为正方形，数值越大越宽」；set_hud_edge_title「离边距离」、
  _summary「打左转向灯时画面在左侧，打右转向灯时在右侧；数值为与该侧边缘的距离，0 为贴边，50 为居中」；
  set_hud_vertical_title「上下位置」、_summary「0 为最上，100 为最下」；set_hud_opacity_title「画面透明度」（同「按钮透明度」，不带说明）；
  set_hud_contrast_title「白天对比度」、_summary「数值越大，暗部越暗，画面在 HUD 上不发白；100 为原画面」；
  set_hud_contrast_night_title「夜间对比度」、_summary「车辆处于夜间模式时使用；夜间画面较暗，数值过大会使画面整体变黑」；
  set_hud_night_title「夜间亮度」、_summary「车辆处于夜间模式时，在「画面透明度」的基础上按此比例调暗；100 为不调暗」；
  set_hud_fade_title「边缘渐隐」、_summary「画面四边渐隐的宽度，占短边的百分比；0 为硬边」。英文、马来文见 strings.xml。
- 2026-10-22 批准（HUD 不看最低车速，改已批的 set_side_view_min_speed_summary）：「低于此车速时中控屏上不显示，HUD 不受此限；0 为不限」/
  Not shown on the center screen below this speed (the HUD isn't affected); 0 means no limit /
  Tidak dipaparkan pada skrin tengah di bawah kelajuan ini (HUD tidak terjejas); 0 bermaksud tiada had。
  set_side_view_summary（「在屏幕该侧显示」）不改：HUD 也是一块屏，下面一行「显示位置」写明在哪。
- 2026-10-22 批准（关于页「开源与来源」FerixzTanz 那一条加上 HUD，车主要求更新致谢）：about_credits_contributors 里 FerixzTanz 那一条改为「• FerixzTanz（GitHub）—— 盲区画面的最初代码和实车研究，以及把盲区画面投到 HUD 上的做法（来自他的 CAMCORDER）。盲区画面默认的角度和窗口大小、HUD 上画面的默认设置，都是他在自己的 7X 上实车调出来的，非常感谢他细致的参数调整。」
  English「• FerixzTanz (GitHub) — the original code and on-car research for Blind spot view, and showing it on the HUD (from his CAMCORDER). Its default angles and window size, and the HUD picture defaults, are the ones he tuned on his own 7X. Many thanks for his careful parameter tuning.」（关于页只有中英两份）。
- 2026-10-22 批准（前后座舱只用一次，暂时的规矩）：「编辑视频流配置」前座舱、后座舱两张卡片上的一行 editor_cabin_one_shot
  「因造成车机不稳定等原因，此设置无法固化，用户离车后自动取消」—— 中文是项目所有者定的原话（已定，不改）；
  English「This setting can't be kept because it can make the head unit unstable, among other reasons. It turns off automatically after you leave the car.」；
  Bahasa Melayu「Tetapan ini tidak dapat dikekalkan kerana boleh menjadikan unit kepala tidak stabil, antara sebab lain. Ia dimatikan secara automatik selepas anda meninggalkan kenderaan.」。
- 2026-10-22 批准（前后座舱离车后去掉、不再恢复）：改已批的 set_screen_off_keep_summary，删掉「亮屏后前后座舱恢复录制」那半句 ——
  「熄屏后只录制环视。未开启哨兵模式时，车机休眠期间录制暂停，唤醒后自动恢复。关闭本项，熄屏后停止录制。」；英文、马来文同样删掉那半句。
  这条规矩拿掉时改回原来那句。（2026-10-23 起被下面那条取代。）
- 2026-10-23 批准（只有前座舱只用一次，后座舱恢复一般的安排）：预设改名 opt_model_zeekr_multi / status_profile_composite_multi
  「极氪7X（环视 + 后座舱）」—— 中文照项目所有者说的「环视 + 后座舱」；English「Zeekr 7X (surround + rear cabin)」；
  Bahasa Melayu「Zeekr 7X (sekeliling + kabin belakang)」。editor_cabin_one_shot 文字不变，只留在前座舱那张卡片上。
- 2026-10-23 批准（后座舱亮屏后又会接回录制）：set_screen_off_keep_summary 补上后座舱那半句 ——
  「熄屏后只录制环视，后座舱在亮屏后恢复录制。未开启哨兵模式时，车机休眠期间录制暂停，唤醒后自动恢复。关闭本项，熄屏后停止录制。」；
  English「Records only the surround view with the screen off; rear cabin recording resumes when the screen turns on. Without Sentry Mode, …」；
  Bahasa Melayu「Hanya merakam paparan sekeliling ketika skrin padam; rakaman kabin belakang disambung semula apabila skrin hidup. Tanpa Mod Sentry, …」。
- 2026-10-23 批准（设置整理第一轮：时间水印和录制规格同开同关，ui-spec §十一）：set_watermark_on / set_watermark_off ——
  开「在录像和照片上叠加日期和时间，录像另外标注分辨率、实测帧率、编码和实时码率；预览画面中不显示」、关「录像和照片不叠加日期、时间和录制规格」；
  English「Adds the date and time to videos and photos, and the resolution, measured frame rate, codec and live bitrate to videos; not shown in the preview」/
  「No date, time or recording specs on videos or photos」；
  Bahasa Melayu「Menambah tarikh dan masa pada video dan foto, serta resolusi, kadar bingkai sebenar, kodek dan kadar bit semasa pada video; tidak dipaparkan dalam pratonton」/
  「Tiada tarikh, masa atau spesifikasi rakaman pada video atau foto」。
- 2026-10-23 批准（设置整理第一轮：行驶信息条改成开关加下一层）：set_info_bar_summary「在环视录像画面下方附加一栏车辆信号。试验性功能。」/
  「Adds a strip of vehicle signals below the surround view video. Experimental.」/「Menambah jalur isyarat kenderaan di bawah video paparan sekeliling. Percubaan.」；
  行尾的值 set_info_bar_value「已选 %1$d 项」/「%1$d selected」/「%1$d dipilih」。
- 2026-10-23 批准（设置整理第二轮：存储页，ui-spec §十一）：
  - set_storage_saved_in「录像保存在 %1$s」/「Videos are saved in %1$s」/「Video disimpan di %1$s」（选盘框的标题下面）。
  - 存储上限一行：标题 set_storage_limits_title「存储上限」/「Storage caps」/「Had storan」；行尾 set_storage_limits_value
    「录像 %1$s · 照片 %2$s」/「Videos %1$s · Photos %2$s」/「Video %1$s · Foto %2$s」；框里两项「录像」「照片」（Videos / Photos、Video / Foto）；
    两个输入框下面的说明 set_storage_limits_message「超出上限时自动清理最旧的文件，只删除本应用录制、拍摄且未锁定的；录像在剩余空间不足时也会清理，
    照片每小时检查一次。留空或填 0 表示不限制：不自动删除，录像在空间不足时停止录制。」（英文、马来文同义）。
  - 锁定影像一行：set_footage_lock_summary「在回放中或用悬浮按钮手动锁定。锁定的录像和照片不会被自动清理，
    也无法直接删除（需先解锁）；锁定的文件占满空间时停止录制。」（英文、马来文同样补上悬浮按钮）；附加项小标题 set_footage_lock_auto
    「自动锁定」/「Auto lock」/「Kunci automatik」；按钮 set_footage_lock_flash_chip「闪远光」/「Flash to pass」/「Kelip lampu tinggi」、
    set_footage_lock_horn_chip「鸣笛」/「Horn」/「Hon」（名字是项目所有者定的，按钮置灰、按不动）；
    行尾 set_footage_locked_value「已锁定 %1$d 个 · %2$s」/「%1$d locked · %2$s」/「%1$d dikunci · %2$s」，
    关着时 set_footage_locked_value_unprotected「已锁定 %1$d 个 · %2$s，不受保护」/「…, not protected」/「…, tidak dilindungi」。
  - msg_storage_full_stopped / msg_storage_full_refuse 里引用的标题改成「未设置录像的「存储上限」」
    （「U 盘已满，录制已停止。未设置录像的「存储上限」，不会自动清理旧录像。」；英文、马来文没有引用标题，不动）。
- 2026-10-23 批准（存储页选盘框选项下面的说明，意思是项目所有者给的：推荐 USB-A 口、实测 Type-C 口下车后断电、
  之后的录制进 USB-A 口的 U 盘）：set_storage_port_note 取代 set_storage_sentry_note ——
  「推荐选择 USB-A 口的 U 盘。经实测，下车后 Type-C 口会断电，之后如仍在录制，将录制到 USB-A 口的 U 盘。」/
  「A drive on the USB-A port is recommended. Testing shows the Type-C port loses power after you leave the car; any recording after that goes to the drive on the USB-A port.」/
  「Pemacu pada port USB-A disyorkan. Ujian menunjukkan port Type-C terputus kuasa selepas anda keluar dari kereta; sebarang rakaman selepas itu disimpan ke pemacu pada port USB-A.」。
- 2026-10-23 批准（设置整理第三轮：超级镜子页，ui-spec §十一）：
  - 鱼眼校正一行的行尾 set_rearview_fisheye_value「视野 %1$d°」/「Field of view %1$d°」/「Medan pandangan %1$d°」；
    拖动条框的标题和说明用已批的 set_rearview_fov_title、set_rearview_fov_summary。
  - 窗口一行：标题用已批的 set_group_window「窗口」；说明 set_rearview_window_summary「画面比例不变，窗口形状只决定可见范围」
    （取自已批的 set_rearview_height_summary 后半句）/「The picture keeps its proportions; the window shape only sets how much is visible」/
    「Nisbah gambar kekal; bentuk tetingkap hanya menentukan berapa banyak yang kelihatan」；行尾 set_rearview_window_value
    「宽度 %1$d 像素 · 高度 %2$d 像素」（写法是项目所有者定的）/「Width %1$d px · Height %2$d px」/「Lebar %1$d px · Tinggi %2$d px」；
    按钮 action_reset「重置」/「Reset」/「Set semula」；先问的那一句 dlg_rearview_reset_title「重置窗口与画面？」/
    「Reset window and view?」/「Set semula tetingkap dan paparan?」，正文用已批的 set_rearview_reset_summary。
  - 窗口编辑框下面的提示 rearview_editor_hint「拖动边或角调整宽度和高度，也可以双指缩放。拖动框内可以移动，位置不保存。」/
    「Drag an edge or corner to change the width and height, or pinch with two fingers. Drag inside the frame to move it;
    the position is not saved.」/「Seret tepi atau sudut untuk menukar lebar dan tinggi, atau cubit dengan dua jari.
    Seret di dalam bingkai untuk mengalihkannya; kedudukan tidak disimpan.」；按钮用已有的「取消」「保存」，框里的宽高同行尾。
  - 删掉：set_rearview_width_title、set_rearview_height_title、set_rearview_height_summary、set_rearview_reset_title、
    set_rearview_camera_label_summary（方向标签成了附加项，没有说明）、set_rearview_button_mode_title（换成切换方式）、
    set_group_views（这一页不分组）。
  - 切换方式的两个选项是项目所有者定的名字：opt_rearview_switch_swipe「滑动切换」/「Swipe」/「Leret」、
    opt_rearview_switch_tap「点按切换」/「Tap」/「Ketik」；选到点按切换时用已批的 set_rearview_button_mode_summary 提示一句。
- 2026-10-23 批准（超级镜子页切换方式那一行的名字、检查更新加「接收 Alpha 版」）：
  - set_rearview_switch_mode_title「切换方式」/「Switch views by」/「Tukar paparan dengan」（两个选项见上面已批的那一条）。
  - set_update_alpha_title「接收 Alpha 版」/「Include alpha releases」/「Termasuk keluaran alpha」；
    set_update_alpha_summary「Alpha 版是开发中的测试版本，可能不稳定」/「Alpha releases are test builds still in development
    and may be unstable」/「Keluaran alpha ialah binaan ujian yang masih dibangunkan dan mungkin tidak stabil」。
    随「接收 Beta 版」：Beta 关着时这一行不可用（说明里不另写）。
- 2026-10-23 批准（设置整理第四轮：悬浮按钮、界面、开发者选项，ui-spec §十一）：
  - 悬浮按钮：「外观」那一行用已批的 set_group_appearance；行尾 set_floating_appearance_value「%1$d dp · %2$d%%」
    （三种语言一样）；框里三根用已批的「按钮大小」「按钮透明度」「时长文字大小」；先问的那一句 dlg_floating_reset_title
    「重置悬浮按钮？」/「Reset floating button?」/「Set semula butang terapung?」，正文用已批的 set_reset_floating_summary。
    附加项用已批的「显示录制时长」「锁定位置」。删掉：set_group_behavior、set_group_position、set_reset_floating_title、
    set_floating_duration_summary、set_floating_lock_summary（成了附加项，没有说明）。
  - 界面：鱼眼校正一行的说明 set_fisheye_scope_summary「用于主界面预览、照片回放和录像回放」/「Applies to the live preview,
    photos and videos」/「Untuk pratonton langsung, foto dan video」（取自已批的 set_fisheye_projection_summary 后半句）；
    行尾 set_fisheye_value「%1$s · %2$d°」（三种语言一样）；框里拖动条用已批的「校正视野」和它的说明。
    删掉：set_fisheye_projection_title、set_fisheye_projection_summary、set_group_main_screen（界面、开发者选项都不再有这一组）。
  - 开发者选项：组名 set_group_experiments「试验性功能」/「Experimental」/「Percubaan」；
    熄屏录制行尾 set_screen_off_wake_value「最长 %1$s 小时」/「Up to %1$s h」/「Sehingga %1$s jam」，
    改已批的 set_screen_off_summary（「下方」没有了）——「熄屏时若正在录制，继续录制环视并阻止车机休眠，最长不超过设定的时长」/
    「…keep the head unit awake for up to the set time」/「…sehingga tempoh yang ditetapkan」；
    录制声音行尾的短名字 dev_footage_audio_source_raw_short「原始」/「Raw」/「Asal」、dev_footage_audio_source_call_short
    「通话」/「Call」/「Panggilan」；模拟声浪行尾 dev_drive_sound_value「%1$s · %2$s」（三种语言一样）；
    dev_side_view_calibration_title「盲区画面标定」/「Blind spot view calibration」/「Kalibrasi paparan titik buta」，
    行尾 dev_side_view_calibration_value「朝后 %1$d° · 朝外 %2$d° · 视野 %3$d°」/「Back %1$d° · Out %2$d° · Field %3$d°」/
    「Belakang %1$d° · Luar %2$d° · Medan %3$d°」。删掉：set_image_adjust_reset_title（成了行尾的「重置」）。
- 2026-10-23 批准（设置整理第五轮：系统页，ui-spec §十一；名字照项目所有者批的建议）：
  - set_settings_backup_title「设置备份」/「Settings backup」/「Sandaran tetapan」；说明用已批的 set_settings_import_summary；
    › 前面 action_import「导入」/「Import」/「Import」，行尾按钮 action_export「导出」/「Export」/「Eksport」。
    删掉：set_settings_export_title、set_settings_export_summary、set_settings_import_title（导出到哪由导出后的提示说）。
  - 改名 set_vehicle_info_title「车辆信号（试验性）」/「Vehicle signals (experimental)」/「Isyarat kenderaan (percubaan)」
    （原「系统信息（试验性）」/ System info / Maklumat sistem）。
  - 改已批的 set_auto_start_summary：「保持应用在后台运行。车机重启或应用被系统关闭后自动重新启动，并恢复已开启的功能。
    关闭后不再自动启动。」/「…restarts it and restores the features that were on. When off, it isn't restarted.」/
    「…memulakannya semula dan memulihkan ciri yang dihidupkan. Jika dimatikan, apl tidak dimulakan semula.」。
- 2026-10-23 批准（存储页：自动锁定加「双闪」，storage-spec §车机信号自动锁定）：按钮 set_footage_lock_hazard_chip「双闪」
  （项目所有者说的名字）/「Hazard lights」/「Lampu kecemasan」（术语表「闪远光 / 双闪」那一行）；锁上时的提示 msg_hazard_locked
  「双闪：已锁定前 1 分钟起的录像片段，到关闭双闪为止」/「Hazard lights: locked the clips from 1 minute before, until the
  hazard lights go off」/「Lampu kecemasan: klip dari 1 minit sebelumnya telah dikunci, sehingga lampu kecemasan dimatikan」。
- 2026-10-23 批准（存储页：「双闪」按钮下面的一行小字，意思是项目所有者给的）：set_footage_lock_hazard_note
  「紧急制动时车辆会自动打开双闪警示灯，开启「双闪」后将同时锁定制动前后的录像。」/
  「In emergency braking the vehicle turns on its hazard lights automatically, so with Hazard lights on, footage from before
  and after the braking is locked as well.」/「Semasa brek kecemasan, kenderaan menghidupkan lampu kecemasan secara automatik;
  dengan Lampu kecemasan dihidupkan, rakaman sebelum dan selepas brek turut dikunci.」。
- 2026-10-23 批准（设置整理第六轮，项目所有者直接定的删减，ui-spec §十一）：
  - 存储页不分组：删掉 set_group_cleanup「自动清理」/「Automatic cleanup」/「Pembersihan automatik」
    （另两组的名字就是组里那一行的名字，字符串留给那两行）。
  - 悬浮按钮那一行的说明删掉后半句：set_recording_floating_summary「悬浮显示录制状态」/
    「Shows recording status in a floating button」/「Menunjukkan status rakaman dalam butang terapung」。
  - 「操作按钮位置」不写说明：删掉 set_rail_side_summary「建议选择驾驶座一侧」/「Put them on the driver's side」/
    「Letak di sebelah pemandu」。
- 2026-10-23 批准（熄屏持续录制的说明短三个字，项目所有者要的）：set_screen_off_keep_summary
  「熄屏后只录制环视，后座舱亮屏后恢复录制。未开启哨兵模式时，车机休眠期间录制暂停，唤醒后恢复。关闭本项，熄屏后停止录制。」
  （删了「在」「自动」，意思不变）；英文、马来文本来就没有这两处，不动。（2026-10-27 起被下面那条取代。）
- 2026-10-24 批准（项目所有者改名）：悬浮按钮的附加项 set_floating_duration_title「录制时长」/「Recording time」/
  「Masa rakaman」（原「显示录制时长」/ Show recording time / Tunjuk masa rakaman）。
- 2026-10-24 批准（录制声音挪到「设置 → 录制」、正式功能默认开；模拟声浪挪到「设置 → 系统」，项目所有者）：
  - 录制声音的字符串改名 dev_footage_audio_* → set_footage_audio_*。标题 set_footage_audio_title「录制声音」/「Record sound」/
    「Rakam bunyi」（去掉「（试验）」）；说明 set_footage_audio_summary「环视录像同步录制车内外的声音，需要录音权限」/
    「Records the sound inside and outside the car with the surround view; needs the microphone permission」/
    「Merakam bunyi di dalam dan luar kereta bersama paparan sekeliling; memerlukan kebenaran mikrofon」；来源去掉安卓的内部名：
    set_footage_audio_source_raw「原始（不经处理，声音较小）」/「Raw (unprocessed, quieter)」/「Asal (tanpa pemprosesan, lebih perlahan)」、
    set_footage_audio_source_call「通话（经降噪和回声消除）」/「Call (noise reduction and echo cancellation)」/
    「Panggilan (pengurangan hingar dan pembatalan gema)」。麦克风来源、两个短名字、没权限时那一句（msg_footage_audio_no_permission）照旧。
  - 模拟声浪的标题 dev_drive_sound_title 中文改「模拟声浪（试验性）」（试验性功能统一用这个后缀，见术语表；英文、马来文本来就是
    (experimental) / (percubaan)）。
  - 删掉 set_group_experiments「试验性功能」/ Experimental / Percubaan（开发者选项不再有这一组）。
- 2026-10-24 批准（「模拟声浪」页的标准模式开关，名字是项目所有者选的 A；声浪会话原草稿「标准模式也启用」）：
  dev_drive_sound_standard_title「标准模式下播放」/「Play in Standard mode」/「Main dalam mod Standard」；
  dev_drive_sound_standard_summary「在标准模式下也播放模拟声浪，换挡比运动模式平和。关闭时只在运动模式下播放。」/
  「Plays the simulated drive sound in Standard mode too, with calmer shifting than Sport. When off, only Sport mode plays it.」/
  「Turut memainkan bunyi pemanduan simulasi dalam mod Standard, dengan pertukaran gear yang lebih tenang berbanding mod Sukan.
  Apabila dimatikan, hanya mod Sukan memainkannya.」。
- 2026-10-24（项目所有者：存储位置选的是哪就只写哪，选 U 盘、盘不在时不再落到内置存储）：删掉 msg_sd_fallback
  「未检测到 U 盘，已改为录制到内置存储」和 dlg_internal_reason_fallback「已选择 U 盘，但当前未检测到，录像会落到内置存储。」
  （三种语言），这两种情况没有了；没有 U 盘时照旧用 msg_refuse_no_external / dlg_no_external_*。
- 2026-10-24（项目所有者纠正上一条：降级保留，只在开发者选项打开时；降级了要有明确说明；U 盘挂回来就写回去）：
  放回 msg_sd_fallback「未检测到 U 盘，已改为录制到内置存储」和 dlg_internal_reason_fallback
  「已选择 U 盘，但当前未检测到，录像会落到内置存储。」（三种语言，以前批过的原文）。status_recording_fallback
  「已改为录制到 %1$s（%2$s 不可用）」除了状态条，也用在改写那一下的提示和设置里「存储位置」那一行；
  选的盘认不出（自动找 U 盘、一次都没找到过）时这三处用 msg_sd_fallback。没有新句子。
- 2026-10-27 批准（熄屏放开相机：黑满 30 秒时环视看哨兵模式留或放，lifecycle-spec §3.3）：set_screen_off_keep_summary
  「开启哨兵模式时，熄屏后继续录制环视，后座舱亮屏后恢复录制；未开启时，熄屏后暂停录制，亮屏后恢复。关闭本项，熄屏后停止录制。」
  （项目所有者：还是太复杂，先这样）。英文、马来文 2026-10-27 照草稿批准、换上：
  English「With Sentry Mode on, keeps recording the surround view after the screen turns off; rear cabin recording resumes when
  the screen turns on. Without Sentry Mode, recording pauses when the screen turns off and resumes when it turns on. When off,
  recording stops once the screen turns off.」/
  Bahasa Melayu「Apabila Mod Sentry dihidupkan, terus merakam paparan sekeliling selepas skrin padam; rakaman kabin belakang
  disambung semula apabila skrin hidup. Tanpa Mod Sentry, rakaman dijeda apabila skrin padam dan disambung semula apabila skrin hidup.
  Jika dimatikan, rakaman berhenti apabila skrin padam.」。
- 2026-10-30 批准（灵动贴，`button.SmartButtons`；项目所有者看过页面示意后定「这样可以了」）：页名 set_section_floating_page
  「悬浮键与灵动贴」（项目所有者定：只改页名这一处，页里和别处照旧叫「悬浮按钮」，术语表里的「悬浮按钮」不动）；页里两个小标题
  set_section_floating「悬浮按钮」、set_group_smart_button「灵动贴（试验性）」；set_smart_button_search_title「搜索灵动贴」，
  set_smart_button_search_summary「连接后可为单击、双击各选一个动作」；dlg_smart_button_search_note「按一下灵动贴，它就会出现在上方」；
  smart_button_name「灵动贴 %1$s」（地址后两段）；smart_button_battery「电量 %1$d%%」；smart_button_summary「单击：%1$s；双击：%2$s」；
  set_smart_button_single「单击」、set_smart_button_double「双击」；smart_button_action_none「不使用」；
  smart_button_action_drive「切换到%1$s模式」（模式名和「车辆信号」同一份）；dlg_smart_button_delete_title「删除这个灵动贴？」，
  dlg_smart_button_delete_msg「删除后按它不再触发动作；要再用，需重新搜索并连接。」；msg_smart_button_connected「已连接灵动贴 %1$s」；
  msg_smart_button_bluetooth_off「请先打开蓝牙」；msg_smart_button_no_bluetooth「这台车机没有蓝牙」；
  msg_smart_button_no_permission「没有「附近的设备」权限，无法搜索灵动贴」；msg_drive_mode_failed「驾驶模式没有切换」。
  英文、马来文 2026-10-30 照草稿批准（项目所有者：「文字部分是可以的」）：灵动贴译 Smart button / Butang pintar。
  页名 Floating button and smart buttons / Butang terapung dan butang pintar；小标题 Smart buttons (experimental) / Butang pintar (percubaan)；
  Find smart buttons / Cari butang pintar；After connecting, choose an action for single and double press / Selepas disambungkan, pilih tindakan untuk
  tekan sekali dan tekan dua kali；Press the smart button and it appears above. / Tekan butang pintar dan ia akan muncul di atas.；
  Smart button %1$s / Butang pintar %1$s；Battery %1$d%% / Bateri %1$d%%；Single press: %1$s; double press: %2$s / Tekan sekali: %1$s; tekan dua kali: %2$s；
  Single press / Tekan sekali；Double press / Tekan dua kali；None / Tiada；Switch to %1$s mode / Tukar ke mod %1$s；
  Delete this smart button? / Padam butang pintar ini?；Pressing it will no longer do anything. To use it again, find and connect it again. /
  Menekannya tidak akan melakukan apa-apa lagi. Untuk menggunakannya semula, cari dan sambungkannya semula.；Smart button %1$s connected /
  Butang pintar %1$s disambungkan；Turn on Bluetooth first / Hidupkan Bluetooth dahulu；This head unit has no Bluetooth / Unit kepala ini tiada Bluetooth；
  Without the Nearby devices permission, smart buttons can't be found / Tanpa kebenaran Peranti berdekatan, butang pintar tidak dapat dicari；
  Drive mode didn't change / Mod pemanduan tidak bertukar。
  2026-11-04 搜索改成绑定（项目所有者定的做法）：set_smart_button_search_title、set_smart_button_search_summary、
  dlg_smart_button_search_note、msg_smart_button_connected 删掉，由下面绑定的几条代替；dlg_smart_button_delete_msg、
  msg_smart_button_no_permission 里的「搜索」「连接」改成「绑定」（2026-11-05 批准，见下面「灵动贴绑定那一批」）。
- 2026-11-04 批准（灵动贴绑定，项目所有者看过设计里的文字：「文字描述没问题」）：set_smart_button_bind_title「绑定灵动贴」；
  绑定框里的 dlg_smart_button_bind_note「长按灵动贴约 3 秒，直到背光闪烁」。
- 2026-10-30（项目所有者同意更新首启说明框）：guide_3 去掉「操作按钮可在「设置 → 界面 → 操作按钮位置」中放到驾驶座一侧。」（三种语言）：前一个框已经问过驾驶座在哪一侧，提示里也写了这条路径。没有新句子。
- 2026-11-03 批准（盲区画面：后视镜上的灯、中控屏上的位置和大小，项目所有者要的功能）：
  set_side_view_blind_spot_title「盲区指示灯亮时显示」/ Show when the blind spot light is on / Papar apabila lampu titik buta menyala；
  set_side_view_blind_spot_summary「后视镜上的盲区指示灯亮时显示该侧画面，不必打转向灯，不受最低车速限制」/
  Shows that side when the blind spot light on the side mirror comes on, without the turn signal; Minimum speed doesn't apply /
  Memaparkan sebelah itu apabila lampu titik buta pada cermin sisi menyala, tanpa lampu isyarat; Kelajuan minimum tidak terpakai；
  set_side_view_door_warning_title「开门预警亮时显示」/ Show when the door open warning is on / Papar apabila amaran buka pintu menyala；
  set_side_view_door_warning_summary「停车后开门预警亮起时显示该侧画面」/ Shows that side when the door open warning comes on after parking /
  Memaparkan sebelah itu apabila amaran buka pintu menyala selepas meletak kenderaan；
  set_side_view_place_title「中控屏上的位置和大小」/ Position and size on the center screen / Kedudukan dan saiz pada skrin tengah；
  set_side_view_place_summary「左右两个画面以屏幕中线对称，只能在这里调整」/ The left and right views mirror each other across the middle
  of the screen and can only be adjusted here / Paparan kiri dan kanan bercermin merentasi tengah skrin dan hanya boleh dilaraskan di sini；
  set_side_view_place_value 照超级镜子窗口那一行（set_rearview_window_value）写「宽度 %1$d 像素 · 高度 %2$d 像素」；
  编辑框提示 side_view_editor_hint「拖动框内移动，拖动边或角、或双指缩放调整大小，画面比例不变。另一个框左右对称跟着变。」/
  Drag inside a frame to move it; drag an edge or corner, or pinch, to resize. The aspect ratio stays the same, and the other frame mirrors it. /
  Seret di dalam bingkai untuk mengalihkannya; seret tepi atau sudut, atau cubit, untuk mengubah saiz. Nisbah kekal sama, dan bingkai satu
  lagi bercermin dengannya.；框上的标签 side_view_editor_left / _right 用已批的「左侧」「右侧」（同 opt_rail_left / _right）。
  批过的 set_side_view_min_speed_summary 前面加了「打转向灯时，」/ When the turn signal is on, / Apabila lampu isyarat menyala,：
  后视镜上的灯不看最低车速，原句不加就和实际不符。
- 2026-11-03 批准（关于页致谢里 SW 那一条，2026-11-01 项目所有者要求和 README 一样感谢积极测试和反馈）：about_thanks_body
  「• SW（同一个群组）—— 分享了 AVM Recorder 这个项目的信息，让我知道这条路有人走通过；后来也一直积极测试和反馈。」/
  「• SW (same group) — shared the AVM Recorder project, which showed it could be done, and has kept testing actively and sending feedback.」
- 2026-11-03 批准（车外语音，2026-11-01 加）：悬浮按钮、灵动贴的选项 floating_action_play_outside_voice「车外喇叭播放礼让语音」/
  Play the courtesy message on the exterior speaker / Mainkan mesej budi bahasa pada pembesar suara luar；放不了的提示 msg_outside_voice_failed
  「车外喇叭没有播放」/ The exterior speaker didn't play / Pembesar suara luar tidak memainkan mesej。
- 2026-11-03 批准（灵动贴手排模式）：中文是项目所有者 2026-10-31 批的 —— smart_button_action_drive_up「驾驶模式向上」、smart_button_action_drive_down
  「驾驶模式向下」、smart_button_action_gear_up「升挡（模拟声浪）」、smart_button_action_gear_down「降挡（模拟声浪）」。英文、马来文 2026-11-03 照草稿批准：
  Drive mode up / Mod pemanduan naik；Drive mode down / Mod pemanduan turun；Shift up (simulated drive sound) / Naik gear (bunyi pemanduan simulasi)；
  Shift down (simulated drive sound) / Turun gear (bunyi pemanduan simulasi)。
- 2026-11-03 批准（「模拟声浪」，2026-10-24 起在设置 → 系统；2026-10-21 批准以后改过、加过的，批准时的原文见上面 2026-10-21 那一条）：
  dev_drive_sound_summary 现在是「运动模式下（可选标准模式）按油门、车速和加减速合成发动机声，从「播放喇叭」选的喇叭播放，
  车内喇叭跟随媒体音量。停车时切换到这些模式会先播放启动声。」（2026-10-24 照本规范补了句末「。」，英文、马来文补了句号）/「In Sport mode (optionally Standard too), …Switching to these
  modes while stopped plays an engine start」/「Dalam mod Sukan (dan mod Standard jika dipilih), …Bertukar ke mod ini semasa
  berhenti memainkan bunyi enjin dihidupkan」（2026-10-21 实车后去掉「；倒挡时音量降低 6 dB」：车机自己在倒挡压低音量，车主定声浪
  不再另降；2026-10-24 加「播放喇叭」时改了「从车内喇叭播放并跟随媒体音量」；同一天车主加标准模式，又定标准模式要自己打开）；
  标准模式的开关 2026-10-24 车主改了名字、批了，见上面 2026-10-24 那一条；
  dev_drive_sound_volume_title 的选项改成 −6 / −3 / 0 dB，默认 0 dB（车主 2026-10-21 实车：−12 dB 太小，最低 −6 dB 就够）。
  播放喇叭（2026-10-24 加，车主要外放测试：车内、车外、车内和车外）：dev_drive_sound_output_title「播放喇叭」/ Speakers /
  Pembesar suara，三档 dev_drive_sound_output_cabin「车内喇叭」/ Cabin speakers / Pembesar suara kabin（默认）、
  dev_drive_sound_output_outside「车外喇叭」/ Exterior speaker / Pembesar suara luar、dev_drive_sound_output_both「车内和车外」/
  Cabin and exterior / Kabin dan luar。
  车外线路、车外音量（2026-10-24 加，车主：两个逻辑喇叭自己选；车外音量过低、音量键调不到车外；「播放喇叭」用到车外时才显示）：
  dev_drive_sound_route_title「车外线路」/ Exterior route / Laluan luar，两档 dev_drive_sound_route_notify「BUS12（外部通知）」/
  BUS12 (outer notify) / BUS12 (pemberitahuan luar)（默认）、dev_drive_sound_route_playback「BUS11（外部播放）」/
  BUS11 (outer playback) / BUS11 (main balik luar)；dev_drive_sound_exterior_volume_title「车外音量」/ Exterior volume /
  Kelantangan luar（选项直接写 dB 数：0 / +6 / +12 / +18 dB，默认 +12 dB）。
- 2026-11-03 批准（开发者选项「车辆状态（试验性）」，2026-10-24 项目所有者定面板去掉闪远光、双闪，加刹车、油门深度）：
  set_vehicle_status_summary「在主界面「鱼眼校正」下方，以行驶信息条的图标显示喇叭和刹车、油门深度；喇叭信号暂无法读取」/
  「Shows the horn and the brake and throttle pedals below Straighten on the main screen, using the Driving info bar icons;
  the horn signal can't be read yet」/「Memaparkan hon serta pedal brek dan pendikit di bawah Luruskan pada skrin utama,
  menggunakan ikon Bar maklumat pemanduan; isyarat hon belum dapat dibaca」（「刹车深度」「油门深度」照车辆信号里的名字）。
- 2026-11-03 批准（车辆信号灯光一组的后视镜上的灯，信息条转向灯那一格的边框）：vi_blind_spot_left「左侧盲区指示灯」/
  Left blind spot light / Lampu titik buta kiri；vi_blind_spot_right「右侧盲区指示灯」/ Right blind spot light /
  Lampu titik buta kanan；vi_door_warning_left「左侧开门预警」/ Left door open warning / Amaran buka pintu kiri；
  vi_door_warning_right「右侧开门预警」/ Right door open warning / Amaran buka pintu kanan（「驾驶辅助」一组的「开门预警」是功能开关，不动）。
- 2026-11-04 批准（盲区画面那一行的两个附加项，原来是「盲区画面」页的两个开关）：中文名字是项目所有者定的 ——
  set_side_view_blind_spot_chip「盲区提醒」、set_side_view_door_warning_chip「开门预警」。2026-11-03 批的
  set_side_view_blind_spot_title、set_side_view_door_warning_title 和它们的两句说明不用了，删掉。
- 2026-11-04 批准（熄屏持续录制的说明；意思是项目所有者给的「需搭配哨兵模式，在人离车后，确保车机保持活跃状态，方能录制」，
  照本规范改写后项目所有者定的）：set_screen_off_keep_summary「下车后继续录制环视。需开启哨兵模式，使车机保持唤醒状态。」/
  「Keeps recording the surround view after you leave the car. Requires Sentry Mode to keep the head unit awake.」/
  「Terus merakam paparan sekeliling selepas anda keluar dari kereta. Memerlukan Mod Sentry supaya unit kepala kekal berjaga.」
  （不再写后座舱亮屏后恢复录制、没开哨兵模式时亮屏后恢复：行为不变，只是不写）。
- 2026-11-05 批准（关于页致谢加 LEO，项目所有者当天要求；关于页没有马来文）：about_thanks_body 在
  「Bilibili 极氪7X 车友圈微信群的各位成员」那一条前面加「• LEO（Bilibili 极氪7X 车友圈）—— 提供了一些重要的代码数据。」/
  「• LEO (Bilibili Zeekr 7X owners' circle) — provided important code data.」
- 2026-11-05 批准（灵动贴加动作，项目所有者 2026-11-04 定了做什么）：组名 smart_button_group_*
  「应用功能」「驾驶」「语音与媒体」「座椅与方向盘」「空调」「车身」「灯光与香氛」「场景」/ App、Driving、Voice and media、
  Seats and steering wheel、Climate、Body、Lights and fragrance、Scenes / Apl、Pemanduan、Suara dan media、
  Tempat duduk dan stereng、Penyaman udara、Badan kereta、Lampu dan wangian、Senario；动作名 smart_button_action_*：
  一键运动、语音助手、播放 / 暂停、上一首、下一首、静音 / 取消静音、音量加、音量减、方向盘加热、主驾 / 副驾座椅通风、
  主驾 / 副驾 / 二排左侧 / 二排右侧座椅加热、二排座椅加热、主驾 / 副驾座椅按摩、座椅恢复、空调开关、循环模式、前除霜、后除霜、
  中控锁、后视镜折叠 / 展开、充电口盖、原厂 360 画面（同「车辆信号」页 vi_stock_360）、迎宾灯语、充电灯语、行车灯语、香氛、
  观影模式（主驾）/（副驾）、露营模式、哨兵模式（同术语表）；英文、马来文见 strings.xml。提示：msg_car_action_unavailable
  「无法执行「%1$s」」/ Can't run %1$s / Tidak dapat menjalankan %1$s；msg_car_action_no_change「「%1$s」未生效，此车可能没有该功能」/
  %1$s didn't take effect; this car may not have it / %1$s tidak berkesan; kereta ini mungkin tiada ciri ini；
  msg_car_action_power_saving「超级省电模式下不可用」/ Not available in Super Power Saving mode /
  Tidak tersedia dalam mod Penjimatan Kuasa Super；msg_car_action_standstill「车辆停稳后才能使用」/ Available only when the car
  is stationary / Hanya tersedia apabila kereta tidak bergerak；msg_car_action_no_fragrance「香氛未安装」/ Fragrance isn't installed /
  Wangian tidak dipasang。
- 2026-11-05 批准（车辆信号页后视镜上那四行，名字下面那行小字里的读法，2026-11-03 加；照「功能」「功能·区域 0x1」那几个的写法）：
  vi_kind_setting「设置服务」/ settings service / perkhidmatan tetapan；vi_kind_setting_zone「设置服务·区域 %1$s」/
  settings service·zone %1$s / perkhidmatan tetapan·zon %1$s。前面是管理器上的常量名（不写号码：号码车上按名字取）。
- 2026-11-05 批准（盲区画面的说明，2026-11-04 项目所有者加了淡出，照着改；取代 2026-10-17 批的那一句）：set_side_view_summary
  「打转向灯时在屏幕该侧显示侧方摄像头画面，转向灯关闭 1 秒后开始淡出，再过 1 秒完全消失；倒挡或原厂画面显示时不显示。挂 D 挡时环视保持开启。」/
  「Shows the side camera on the signalling side when the turn signal is on; 1 second after the signal turns off it starts to fade out
  and is gone 1 second later; not shown in reverse or while a factory view is on screen. Surround view stays on in D.」/
  「Memaparkan kamera sisi di sebelah isyarat apabila lampu isyarat dihidupkan; 1 saat selepas lampu isyarat dimatikan ia mula pudar
  dan hilang sepenuhnya 1 saat kemudian; tidak dipaparkan dalam gear undur atau semasa paparan kilang dipaparkan. Paparan sekeliling
  kekal hidup dalam gear D.」（只改了「1 秒后消失」那半句）。
- 2026-11-05 批准（盲区画面那一行的两个附加项，2026-11-04 加）：英文、马来文名字 set_side_view_blind_spot_chip Blind spot alert /
  Amaran titik buta、set_side_view_door_warning_chip Door open warning / Amaran buka pintu（「开门预警」照术语表）；
  按钮下面的一行小字 set_side_view_lamps_note「后视镜上的盲区提醒、开门预警亮起时也显示该侧画面，不必打转向灯，不受最低车速限制」/
  「Also shows that side when the blind spot alert or door open warning on the side mirror comes on, without the turn signal;
  Minimum speed doesn't apply」/「Turut memaparkan sebelah itu apabila amaran titik buta atau amaran buka pintu pada cermin sisi
  menyala, tanpa lampu isyarat; Kelajuan minimum tidak terpakai」（意思照 2026-11-03 批的两句说明合成一句）。
- 2026-11-05 批准（熄屏持续录制的下一层「熄屏后的帧率」，2026-11-04 加；项目所有者看过中文示意）：框的标题 set_screen_off_fps_title
  「熄屏后的帧率」/ Screen-off frame rate / Kadar bingkai skrin padam；选项下面的说明 set_screen_off_fps_note
  「熄屏后只录制环视时按所选帧率录制，录像占用的空间更小；亮屏或开车时恢复视频流配置的帧率。」/「When only the surround view
  is recorded after the screen goes off, it uses the selected frame rate to take up less space. The stream profile frame rate is
  restored when the screen turns on or you start driving.」/「Apabila hanya paparan sekeliling dirakam selepas skrin padam, kadar
  bingkai yang dipilih digunakan supaya rakaman mengambil lebih sedikit ruang. Kadar bingkai profil strim digunakan semula apabila
  skrin hidup atau anda mula memandu.」；选项 opt_screen_off_fps_follow「跟随视频流配置」/ Follow stream profile /
  Ikut profil strim（另两项「10 fps」「3 fps」三种语言一样，行尾写的也是选项的名字）。
- 2026-11-05 批准（灵动贴绑定那一批，2026-11-04 加；绑定框标题和说明的中文 2026-11-04 已批，见上面）：
  - 总开关 set_smart_buttons_title「灵动贴」/ Smart buttons / Butang pintar；说明 set_smart_buttons_summary
    「按下已绑定的灵动贴时执行所选动作；关闭后，不扫描蓝牙」/「Runs the chosen action when a paired smart button is pressed;
    when off, doesn't scan for Bluetooth devices」/「Menjalankan tindakan yang dipilih apabila butang pintar yang dipasangkan ditekan;
    jika dimatikan, tidak mengimbas peranti Bluetooth」。
  - 绑定那一行的说明 set_smart_button_bind_summary「绑定后可为单击、双击各选一个动作」（原来的「连接后…」）/
    After pairing, choose an action for single and double press / Selepas dipasangkan, pilih tindakan untuk tekan sekali dan tekan dua kali；
    绑定框标题、说明的英文、马来文：Pair smart button / Pasangkan butang pintar；Press and hold the smart button for about 3 seconds
    until its backlight flashes / Tekan dan tahan butang pintar selama kira-kira 3 saat sehingga lampu latarnya berkelip；
    连着的时候 dlg_smart_button_bind_connecting「正在连接灵动贴…」/ Connecting to the smart button… / Menyambung ke butang pintar…。
  - 每一台那一行的第二行 smart_button_version「版本 %1$s」/ Version %1$s / Versi %1$s、smart_button_serial「序列号 %1$s」/
    Serial number %1$s / Nombor siri %1$s（两项之间「 · 」）。
  - 提示：msg_smart_button_bound「已绑定灵动贴 %1$s」/ Smart button %1$s paired / Butang pintar %1$s dipasangkan；
    msg_smart_button_already_bound「此灵动贴已绑定」/ This smart button is already paired / Butang pintar ini sudah dipasangkan；
    msg_smart_button_not_found「未找到灵动贴，请重试」/ No smart button found. Try again / Tiada butang pintar ditemui. Cuba lagi；
    msg_smart_button_bind_failed「无法连接灵动贴，请重试」/ Can't connect to the smart button. Try again /
    Tidak dapat menyambung ke butang pintar. Cuba lagi；msg_smart_button_full「最多绑定 %1$d 个灵动贴」/
    Up to %1$d smart buttons can be paired / Sehingga %1$d butang pintar boleh dipasangkan。
  - 改了的两条：dlg_smart_button_delete_msg「删除后按它不再触发动作；要再用，需重新绑定。」/ Pressing it will no longer do anything.
    To use it again, pair it again. / Menekannya tidak akan melakukan apa-apa lagi. Untuk menggunakannya semula, pasangkannya semula.；
    msg_smart_button_no_permission「没有「附近的设备」权限，无法绑定灵动贴」/ Without the Nearby devices permission, smart buttons
    can't be paired / Tanpa kebenaran Peranti berdekatan, butang pintar tidak dapat dipasangkan。
  - 术语表加「绑定」：英文 pair、马来文 pasangkan。
- 2026-11-06 批准（关于页「开源与来源」第一行的版权行，项目所有者当天定、当天批；NOTICE.md 第 8 节的附加条款要求改版保留署名，
  这一行不能删，见 ui-spec 第十二节；关于页只有中英两份）：about_credits_copyright「极氪即刻 © 2026 dts88。本应用不提供任何担保。」；
  English「Zeekr Shortcut © 2026 dts88. Provided without any warranty.」
- 2026-11-06 批准（jlunnn 的 PR #160 收录，项目所有者要求照规范改名、当天确认；「后雾灯」照 vi_rear_fog）：灵动贴动作
  smart_button_action_rear_fog_flash「后雾灯闪烁」/ Rear fog lamp flash / Kelip lampu kabus belakang（原稿带「（红掣）」/ (red button) /
  (butang merah)，去掉了；放在「灯光与香氛」组，和三种灯语在一起）。
- 2026-11-06 批准（关于页署名，项目所有者要求补齐贡献者记录、当天确认；关于页只有中英两份）：
  - about_credits_contributors 末尾「• jlunnn（GitHub）—— 灵动贴的「后雾灯闪烁」动作（来自他的 7X-U）。」；
    English「• jlunnn (GitHub) — the Rear fog lamp flash action for smart buttons (from his 7X-U).」
  - about_thanks_body 在 LEO 前「• Calvin Bui（GitHub，澳洲 7X 车主）—— 在自己的车上实测了空调、驾驶和安全相关的设置，并整理成文档。」；
    English「• Calvin Bui (GitHub, Australian 7X owner) — tested climate, driving and safety settings on his own car and wrote
    up the findings.」
- 2026-11-08 批准（lelelolo 的 PR #173：盲区画面该显示、环视被车机占用时提示一次；项目所有者只留前半句）：
  msg_side_view_camera_in_use「无法显示盲区画面：摄像头正被车机使用」/ Can't show Blind spot view: the car is using the camera /
  Tidak dapat memaparkan Paparan titik buta: kamera sedang digunakan oleh kereta（一句话，按 §3 不带句号）。
- 2026-11-09 批准（盲区画面的情境：三档和中文名字是项目所有者 2026-11-09 定的，取代「盲区画面」那一行的两个附加项）：
  - 三选一的名字 opt_side_view_mode_full / _standard / _minimal「丰富」「标准」「简洁」/ Full、Standard、Minimal /
    Penuh、Piawai、Minimum。
  - 下面一行小字（照选中的那一档换）：set_side_view_mode_full_note「打转向灯，或盲区指示灯、开门预警亮起时显示该侧画面」/
    「Shows that side when the turn signal is on, or when the blind spot light or door open warning comes on」/
    「Memaparkan sebelah itu apabila lampu isyarat menyala, atau apabila lampu titik buta atau amaran buka pintu menyala」；
    set_side_view_mode_standard_note「打转向灯，或开门预警亮起时显示该侧画面」/「Shows that side when the turn signal is on,
    or when the door open warning comes on」/「Memaparkan sebelah itu apabila lampu isyarat menyala, atau apabila amaran buka
    pintu menyala」；set_side_view_mode_minimal_note「往盲区指示灯亮着的一侧打转向灯，或开门预警亮起时显示该侧画面」/
    「Shows that side when signalling toward a side whose blind spot light is on, or when the door open warning comes on」/
    「Memaparkan sebelah itu apabila memberi isyarat ke sebelah yang lampu titik butanya menyala, atau apabila amaran buka pintu
    menyala」。
  - 改 2026-11-05 批的 set_side_view_summary（「打转向灯时」不再都对）：「按所选情境在屏幕该侧显示侧方摄像头画面，
    转向灯或后视镜上的灯熄灭 1 秒后开始淡出，再过 1 秒完全消失；倒挡或原厂画面显示时不显示。挂 D 挡时环视保持开启。」/
    「Shows the side camera on that side of the screen, depending on the chosen mode; 1 second after the turn signal or side
    mirror light goes off it starts to fade out and is gone 1 second later; not shown in reverse or while a factory view is on
    screen. Surround view stays on in D.」/「Memaparkan kamera sisi di sebelah skrin itu mengikut mod yang dipilih; 1 saat
    selepas lampu isyarat atau lampu cermin sisi padam ia mula pudar dan hilang sepenuhnya 1 saat kemudian; tidak dipaparkan
    dalam gear undur atau semasa paparan kilang dipaparkan. Paparan sekeliling kekal hidup dalam gear D.」
  - 改 set_side_view_min_speed_summary（盲区指示灯亮时不看车速）：「打转向灯时，低于此车速中控屏上不显示，
    该侧盲区指示灯亮时和 HUD 不受此限；0 为不限」/「When the turn signal is on, not shown on the center screen below this speed
    (doesn't apply when that side's blind spot light is on, or on the HUD); 0 means no limit」/「Apabila lampu isyarat menyala,
    tidak dipaparkan pada skrin tengah di bawah kelajuan ini (tidak terpakai apabila lampu titik buta sebelah itu menyala, atau
    pada HUD); 0 bermaksud tiada had」。
  - 不用了、已删：set_side_view_blind_spot_chip「盲区提醒」、set_side_view_door_warning_chip「开门预警」、set_side_view_lamps_note。
- 2026-11-11 批准（超级镜子、盲区画面的开关合进分段选择，ui-spec §三「开关合进分段」；第一段的名字、两处说明的删减是项目所有者定的）：
  - opt_off「关闭」/ Off / Mati（英文、马来文照术语表「开关与窗口」的紧凑值标签）。
  - 「方向标签」不再是附加项、单独一行，用回 2026-10-16 批准的 set_rearview_camera_label_summary「在窗口左上角显示当前画面的方向」/
    「Shows the direction of the current view in the top-left corner of the window」/
    「Menunjukkan arah paparan semasa di penjuru kiri atas tetingkap」。
  - set_rearview_button_mode_summary 里「切换范围」换成「超级镜子」：「点击上、下、左、右区域分别切换到前、后、左、右画面；
    「超级镜子」为「前后」或「后视 + 后座舱」时只分上下两半，下半为后视」/「…; with Super mirror set to Front and rear or
    Rear + rear cabin, only the top and bottom halves are used, with the rear view at the bottom」/「…; jika Cermin super ialah
    Depan dan belakang atau Belakang + kabin belakang, hanya separuh atas dan bawah digunakan, dengan paparan belakang di bawah」。
  - set_rearview_reset_summary 去掉「切换范围」（重置不再动「超级镜子」那一行）：「恢复窗口位置、大小、取景、视野角度、鱼眼校正和
    「方向标签」的默认值，并切回后视」/「Restores the default window position and size, framing, field of view, fisheye correction
    and Direction label, and switches back to the rear view」/「Memulihkan kedudukan dan saiz tetingkap, bingkai, medan pandangan,
    pembetulan mata ikan dan Label arah kepada lalai, serta kembali ke pandangan belakang」。
  - set_side_view_summary 只留前半句（项目所有者删掉淡出、倒挡和原厂画面、D 挡那几句）：「按所选情境在屏幕该侧显示侧方摄像头画面」/
    「Shows the side camera on that side of the screen, depending on the chosen mode」/
    「Memaparkan kamera sisi di sebelah skrin itu mengikut mod yang dipilih」（一句话，按 §3 不带句号）。
  - 不用了、已删：set_rearview_views_title「切换范围」（并进「超级镜子」那一行）、set_rearview_summary（项目所有者删掉「超级镜子」
    那一行的说明）。
- 2026-11-12 批准（4.0 界面重做；项目所有者「文字方面全部同意」，同一天另定：「行车画面」不用、分成「超级镜子」「盲区画面」两个分区，
  声音两组收在「通用」，「（试验性）」改成名称旁的标签，五项声音选择对所有人固定、另一种进开发者选项；并确认下面带 * 的两处改写。
  英文、马来文先照草稿上，全部做完后统一整理、再给项目所有者看）。新字符串按名字找：
  - 分区与左栏：set_section_keys「按键」、set_section_general「通用」、set_section_update_about「更新与关于」；左栏每个分区名下面一行状态
    header_recording_on / _off「录制中 · %1$s」「未录制 · %1$s」、header_storage_free「剩余 %1$s」、header_enabled_count「已开启 %1$d 项」、
    header_none_enabled「未开启」。
  - 录制：set_car_model_title「摄像头」（选项「环视」「环视 + 后座舱」，状态条同名）、「录制画质」提到这一页（set_record_quality_per_hour、
    plurals set_record_quality_hours、set_record_quality_custom「自定义 · %1$s」*：各路单独调过时选的那一档照旧亮着，不是「三档都不选中」）、
    set_profile_editor_title「详细参数」、组名 set_group_picture_sound、set_group_stamps_info；opt_screen_off_fps_follow「跟随录制画质」。
  - 存储：set_storage_limits_keep。
  - 盲区画面的 HUD：set_hud_place_title / _value、dlg_hud_place_note、hud_sketch_label、set_hud_brightness_title / _value、
    set_hud_contrast_pair_title / _value。
  - 通用：组名 set_group_display、set_group_maintenance、set_group_exterior_speaker（+ _note）；set_first_run_title「初始设置」/ _summary；
    开发者选项组名 dev_group_sound。变灰的原因 reason_when「「%1$s」为「%2$s」时不可用」。
  - 更新与关于：set_update_channel_title「接收的版本」、opt_channel_stable / _beta / _alpha、set_update_channel_stable / _beta、action_check。
  - 标签 tag_experimental「试验性」：行驶信息条、灵动贴、模拟声浪、车辆状态的名称里去掉「（试验性）」，set_info_bar_summary 末尾的
    「试验性功能。」跟着去掉。
  - 主界面的开关：小标题用已有的 nav_group_switches「开关」；quick_on「开」、quick_off「关」。quick_smart_bound「已绑定 %1$d 个」、
    quick_smart_none「未绑定」随「灵动贴」那一块 2026-11-13 删掉。
  - 初始设置：setup_skip「跳过设置」、setup_back「上一步」、setup_next「下一步」、setup_continue「继续」、setup_enter「进入主界面」；
    七步的名字 setup_step_language「语言」、guide_title「开始之前」（已有）、setup_step_side「驾驶座位置」、setup_step_drive「U 盘」、
    set_section_recording「录制」（已有）、setup_step_features「常用功能」*（原来写的「行车画面与按键」）、setup_step_done「完成」；
    setup_language_note、setup_side_note、setup_side_lhd「左舵车」/ _rhd「右舵车」、setup_drive_found / _space / _missing / _later、
    setup_record_note、setup_features_note*、setup_done_title「设置完成」。正文用已有的 guide_1、guide_2、set_storage_port_note、guide_4。
  - 升级后的一个框：regroup_title「设置已重新整理」、regroup_body*（照新的分区重写的六句），按钮用已有的「知道了」。
    2026-11-13 项目所有者定删掉这个框，两条文字跟着删。
  - 连带修改（引用了旧路径的句子，意思不动）：guide_4「设置 → 通用 → 诊断信息」；dlg_internal_locked_msg、dev_note
    「设置 → 更新与关于 → 关于与致谢」；set_vehicle_status_summary「在主界面的开关下方…」。
  - 不用了、已删：msg_language_hint、msg_rail_side_hint、dlg_rail_side_lhd / _rhd、guide_3（菜单键、超级镜子手势那一段：手势在超级镜子的
    使用指南里）、action_got_it_guide；设置左栏的「返回主界面」「退出应用」；锁定影像的「鸣笛」附加项不摆（读得到喇叭信号再放出来）。
- 2026-11-13 项目所有者批准（主界面录制键旁的键）：record_sentry_on「开启哨兵模式」/ Turn on Sentry Mode / Hidupkan Mod Sentry，
  键上分行写（record_sentry_on_label「开启 / 哨兵模式」，英文、马来文各三行）。没做成的提示用已有的 msg_car_action_unavailable、
  msg_car_action_no_change，名字填已有的「哨兵模式」。
  2026-11-14 项目所有者定：键上的字删掉「开启」，只写 record_sentry_on_label「哨兵模式」/ Sentry Mode / Mod Sentry，三种语言都
  折成两行（中文「哨兵 / 模式」，省宽度）；record_sentry_on「开启哨兵模式」留着，是这个键读给读屏的说明。
- 2026-11-14 项目所有者定（蓝牙按键起名字）：set_smart_button_label「名称 / 位置」/ Name / location / Nama / lokasi
  （项目所有者的原话「名称/位置」，斜杠两边照本规范加空格）。输入框不另写说明：灰字是默认名，保存、取消用已有的。
- 2026-11-13 项目所有者定（录制键里的字要简化，英文原来连小字都写不下）：第二行 record_segment_detail「本段 %1$s / %2$d 分钟」
  删掉，换成 record_recording_detail「录制中 %1$s」/ Recording %1$s / Merakam %1$s（%1$s 是这一次已经录了多久）。
  第三行的小字中文不动；英文、马来文的「熄屏暂停，亮屏后恢复」缩短到两行里写得完：Pauses when screen is off, resumes when on /
  Jeda bila skrin padam, sambung bila hidup（原来是 Pauses with screen off, resumes when the screen turns on /
  Dijeda ketika skrin padam, disambung apabila skrin hidup）。
- 2026-11-14 批准（开发者选项「文件维护」一组第一行的开关；项目所有者：打开文件读时长作后备，放进开发者选项。
  看过截图后定：名称、位置照旧，说明缩成一句）：dev_playback_read_durations_title「录像回放：逐个读取片段时长」/
  Video playback: read each clip's length / Main semula video: baca tempoh setiap klip；
  dev_playback_read_durations_summary「逐个打开片段读取时长后再分组，较慢；分组有误时开启。」/ Opens every clip to read
  its length before grouping, which is slower. Turn on if the grouping is wrong. / Setiap klip dibuka untuk membaca
  tempohnya sebelum dikumpulkan, lebih lambat. Hidupkan jika pengumpulan salah.
  「分组」是项目所有者说这件事时的原话，只在这一句里当动词用；界面上一次从开始到停止的录制仍叫「录像」。
- 2026-11-15 批准（按键动作「车身」一组加关门六项；项目所有者要了这六项，看过预览图后说「继续」）：
  smart_button_action_close_all_doors「关闭所有车门」/ Close all doors / Tutup semua pintu；
  smart_button_action_close_driver_door「关闭主驾门」/ Close driver door / Tutup pintu pemandu；
  smart_button_action_close_passenger_door「关闭副驾门」/ Close passenger door / Tutup pintu penumpang；
  smart_button_action_close_rear_left_door「关闭左后门」/ Close rear left door / Tutup pintu belakang kiri；
  smart_button_action_close_rear_right_door「关闭右后门」/ Close rear right door / Tutup pintu belakang kanan；
  smart_button_action_close_tailgate「关闭后备箱」/ Close tailgate / Tutup but belakang。
  门的叫法同「车辆信号」页（vi_door_*）；没做成时的提示用已有的 msg_car_action_*。
- 2026-11-15 批准（悬浮按钮、灵动贴的动作「截屏」；项目所有者：「用“截屏”，同意」，草稿是「截取屏幕」）：
  floating_action_take_screenshot「截屏」/ Take a screenshot / Ambil tangkapan skrin；
  msg_screenshot_saved「截图已保存」/ Screenshot saved / Tangkapan skrin disimpan；
  msg_screenshot_no_drive「截图失败：未检测到 U 盘」/ No screenshot: no USB drive found /
  Tiada tangkapan skrin: tiada pemacu USB ditemui（照 msg_photo_no_drive 的写法）。截不到用已有的
  msg_car_action_unavailable「无法执行「截屏」」；通知标题就是动作名。
- 2026-11-17 / 11-18 批准（「设置 → 录制」最下面一组哨兵提醒；项目所有者看过样稿：「文字同意」，11-18 改了结构后再「文字同意」）。中文是批准的原文，英文、马来文照本规范起草：
  set_group_sentry_alerts「哨兵提醒」/ Sentry alerts / Amaran Sentry；
  set_sentry_alerts_mode_title「手机订阅模式」/ Phone subscription / Langganan telefon，三段 opt_off、opt_sentry_alerts_ntfy「ntfy」、opt_sentry_alerts_telegram「Telegram」（两个服务名三种语言都照写）；
  set_sentry_alerts_mode_summary：11-18 项目所有者把时间改成布防满 30 秒，新句见下面「待项目所有者确认」；
  set_sentry_alerts_last「上次提醒：%1$s」、set_sentry_alerts_last_failed「上次提醒发送失败：%1$s」；
  set_sentry_alerts_picture_title「附带画面」；set_sentry_alerts_picture_summary 11-18 审查后补了条件，新句见下面「待项目所有者确认」；
  set_ntfy_topic_title「ntfy 话题」、set_ntfy_topic_value「尾号 %1$s」、set_ntfy_topic_summary「点击显示二维码，用手机上的 ntfy 应用扫码订阅」；
  set_ntfy_server_title「ntfy 服务器」、set_ntfy_server_summary「仅支持 https；更换后需重新扫码订阅」、msg_ntfy_server_https_only「仅支持 https」；
  dlg_sentry_alerts_risk_title「开启哨兵提醒？」、dlg_sentry_alerts_risk_body「提醒和画面会发到公开的 ntfy 服务器，知道话题名的人都能查看。话题名随机生成，只保存在本机，请勿分享二维码或截图。如有泄露，可随时更换话题。」、sentry_alerts_action_turn_on「开启」；
  dlg_ntfy_subscribe_title「用手机订阅」、dlg_ntfy_subscribe_steps「在手机上安装 ntfy 应用，扫描二维码订阅。」、dlg_ntfy_subscribe_tail「话题尾号 %1$s」、sentry_alerts_action_rotate「更换话题」、sentry_alerts_action_done「完成」、sentry_alerts_action_test「发送测试」；
  dlg_ntfy_rotate_title「更换话题？」、dlg_ntfy_rotate_body「更换后，旧话题不再收到提醒，手机需重新扫码订阅。新话题同样公开，请勿分享二维码或截图。」、sentry_alerts_action_rotate_confirm「更换」；
  msg_sentry_alerts_test_sent「已发送测试提醒」、msg_sentry_alerts_test_failed「测试提醒发送失败：%1$s」；
  手机上收到的：订阅名用 app_name「极氪即刻」，sentry_alert_title「哨兵提醒」，图上打时间（正文 11-23 跟着触发改了，见下面「待项目所有者确认」）。
- 2026-11-23 批准（哨兵提醒 11-18 写代码时多出来的几句，项目所有者：「全部同意」）：
  sentry_alert_test「测试提醒 · %1$s」/ Test alert · %1$s / Amaran ujian · %1$s；
  sentry_alerts_reason_unreachable「无法连接服务器」/ can't reach the server / tidak dapat menghubungi pelayan，sentry_alerts_reason_timeout「连接超时」，
  sentry_alerts_reason_refused「服务器拒绝（HTTP %1$d）」/ the server refused it (HTTP %1$d) / pelayan menolaknya (HTTP %1$d)；
  sentry_alerts_qr_failed「无法生成二维码」/ Couldn't create the QR code / Tidak dapat mencipta kod QR；
  msg_ntfy_server_address_only「只填服务器地址，如 ntfy.sh」/ Enter only the server address, for example ntfy.sh / Masukkan alamat pelayan sahaja, contohnya ntfy.sh；
  about_credits_copyright 加的署名行「ntfy 提醒由 Fab（Fabbbrrr）设计 - https://github.com/Fabbbrrr」/ ntfy alerts designed by Fab (Fabbbrrr) - https://github.com/Fabbbrrr；
  关于页「隐私与联网」加上哨兵提醒这一种联网（about_privacy_body；触发那半句 11-23 跟着改，见下面）。
- 2026-11-21 批准（「开机自启动」的说明：保活只剩周期任务、停车时前台服务也停了，不再是「保持应用在后台运行」；项目所有者：「同意你的调整和说明」）：
  set_auto_start_summary「车机重启或应用被系统关闭后自动重新启动，上车时恢复已开启的功能。关闭后不再自动启动。」/
  After the head unit restarts or the system closes the app, restarts it; the features that were on come back when you get in.
  When off, it isn't restarted. /
  Selepas unit kepala dimulakan semula atau sistem menutup apl, memulakannya semula; ciri yang dihidupkan dipulihkan apabila anda
  masuk ke dalam kenderaan. Jika dimatikan, apl tidak dimulakan semula.（阿拉伯文照改，同别的阿拉伯文一样等审校。）
- 2026-11-21（回到前台的提示，ui-spec §十九。项目所有者给的草稿是「App已被从后台拉起，开始正常运行，如果没有操作将会在3秒钟
  （倒计时）后退回后台」，要求润色得简练专业；润色后的句子连同三种摆法画给项目所有者看，选了画着这两句的「画面顶部横幅」；
  一并给的短句「应用运行正常，3 秒后返回后台」没有选）：
  return_notice_text「应用已回到前台并正常运行，%d 秒后自动返回后台」/
  The app is back in the foreground and running normally. It returns to the background in %d seconds. /
  Apl kembali ke latar depan dan berjalan seperti biasa. Apl akan kembali ke latar belakang dalam %d saat.
  return_notice_stay「点击屏幕可留在此页」/ Tap the screen to stay / Ketik skrin untuk kekal di sini
  （阿拉伯文照写，同别的阿拉伯文一样等审校。数字每秒减一，英文、阿拉伯文照复数写。）
- 2026-11-23 批准（「地点与自动化」第一步「自动化」那一组，ui-spec §十六；截图和全部中文文字给项目所有者看过：「暂时没有疑问，继续」）：
  strings.xml 里 `set_section_automation` 和 `auto_*` 全部，中文、英文、马来文（阿拉伯文照写，同别的阿拉伯文一样等审校）。
  原厂设置的名字照车上原厂界面逐字写。
- 2026-11-23 批准（「地点与自动化」第二步「地点」，ui-spec §十六；截图和全部中文文字给项目所有者看过：「可以 继续」）：
  strings.xml 里 `auto_group_places`、`auto_place_*`、`auto_trigger_arrive`、`auto_trigger_leave`、`auto_end_arrive`、
  `auto_cond_in_places`、`auto_cond_not_in_places`、`auto_pick_place*`、`auto_pick_in*`、`auto_pick_not_in*`、
  `auto_pick_safety_blocked`、`auto_pick_leave_unavailable`、`auto_template_away*`，中文、英文、马来文（阿拉伯文照写，等审校）。
- 2026-11-23 批准（项目所有者定触发用「哨兵被触发」—— 警戒或报警，只在「熄屏持续录制」正在录时运作；跟着改的这几句项目所有者：「同意」；阿拉伯文照写，等审校）：
  set_sentry_alerts_mode_summary「哨兵模式被触发（警戒或报警）时，推送一条提醒到手机。需开启「熄屏持续录制」，且锁车时正在录制。提醒直接发送，不经过开发者的服务器。」/
  Sends an alert to the phone when Sentry Mode is triggered (warning or alarm). Requires Keep recording when the screen goes off and recording to be running when you lock the car. Alerts are sent directly, not through the developer's servers. /
  Menghantar amaran ke telefon apabila Mod Sentry dicetuskan (amaran atau penggera). Memerlukan Terus merakam apabila skrin padam dan rakaman berjalan semasa kereta dikunci. Amaran dihantar terus, tidak melalui pelayan pembangun.
  set_sentry_alerts_picture_summary「每条提醒附一张环视拼图，大小不超过 100 KB。」/ Adds a surround view picture of up to 100 KB to each alert. /
  Menambah gambar paparan sekeliling hingga 100 KB pada setiap amaran.（条件挪到上一句：整个提醒都要它）；
  手机上收到的正文：sentry_alert_alert「哨兵警戒 · %1$s」/ Sentry warning · %1$s / Sentry berwaspada · %1$s，
  sentry_alert_alarm「哨兵报警 · %1$s」/ Sentry alarm · %1$s / Penggera Sentry · %1$s（替换原来的「双闪亮起」「车灯亮起」）；
  about_privacy_body 哨兵提醒那一条的触发半句（中文、英文两份）。
- 2026-11-25 批准（项目所有者：「同意」；阿拉伯文照写，等审校）尾门开启上限（issue 155，ui-spec §十八；名字照车上原厂设置页「尾门开启上限」/ Tailgate opening limit）：
  auto_setting_tailgate_limit「尾门开启上限」/ Tailgate opening limit / Had bukaan but belakang；auto_value_percent「70%」；
  auto_pick_then_body_desc「尾门开启上限」（「就」里「车身」一组的小字）；
  auto_tailgate_note（拖动条框里）「只在 P 挡、尾门关着时调整。调整时车厢后部会传来两声短促的提示音，表示尾门开启上限已调整。结束时不恢复。」；
  auto_tailgate_beep（规则展开后「就」那一行下面的小字）「调整时车厢后部会传来两声短促的提示音，表示尾门开启上限已调整」
  （提示音那半句是项目所有者 2026-11-24 的原话：「在调整尾门高度时，车厢后部会传来两声短促的提醒声，意为尾门高度已调整」）；
  auto_template_tailgate「按地点设置尾门开启上限」、auto_template_tailgate_desc「当挂入 P 挡，而且在选中的地点，就把尾门开启上限设为选的值」、
  auto_template_tailgate_unavailable「按地点设置尾门开启上限（先在下面的「地点」里添加地点）」。
- 2026-11-27 批准（项目所有者：「同意」；阿拉伯文照写，等审校）分享码（ui-spec §十八「分享码」）：
  action_add「添加」；auto_share_label「分享码」；auto_share_title「分享这条自动化」；
  auto_share_scan「用手机扫码，在 zeekr.autos 打开这一条。」；
  auto_share_how「在另一台车上，到「添加自动化」里选「输入分享码」，输入这串码就能添加，用到的地点换成那台车自己的。」；
  auto_share_too_many_places「不能分享：用到的地点超过 %1$d 个」；auto_share_place_conditions「不能分享：在、不在某些地点的条件各最多一个」；
  auto_share_unsupported「不能分享」；auto_import「输入分享码」、auto_import_desc「添加别人分享的一条，地点换成自己的」；
  auto_import_hint「例如 1EC1 2567」；auto_import_wrong「分享码不对」；auto_import_newer「要更新应用才能添加这一条」；
  auto_import_places_missing「这一条用到 %1$d 个地点，先在下面的「地点」里添加」；auto_import_pick「选择地点」。
- 2026-11-28 批准（项目所有者：「批准，继续」；阿拉伯文照写，等审校）限速（开发者选项，开发阶段；ui-spec §八、§十六「开发者选项」）：
  dev_group_speed_limit「限速」；dev_speed_limit_button_title「悬浮按钮显示限速」；dev_speed_limit_button_summary「按已下载的限速数据，在悬浮按钮中间显示所在道路的限速」；dev_speed_limit_data_title「限速数据」；dev_speed_limit_data_none「未下载」；dev_speed_limit_data_some「已下载：%1$s」；sl_network_title「网络」；sl_network_checking「正在检查…」；sl_network_wifi「Wi-Fi」；sl_network_mobile「移动网络，不下载」；sl_network_unconfirmed「未确认是不是 Wi-Fi」；sl_network_unknown「无法判断，不下载」；sl_network_confirm「当前网络是 Wi-Fi 吗？每个网络只需确认一次，以后连接这个网络时不再询问。」；sl_network_teach_wifi「当前网络算作 Wi-Fi。如果连接的是车辆的移动网络，请选「不是 Wi-Fi」，此后在这个网络下不下载。」；sl_network_teach_mobile「当前网络算作移动网络。如果已连接 Wi-Fi，请选「是 Wi-Fi」。」；sl_network_is_wifi「是 Wi-Fi」；sl_network_not_wifi「不是 Wi-Fi」；sl_group_countries「国家和地区」；sl_catalog_loading「正在获取列表…」；sl_catalog_failed「无法获取列表，请重试」；sl_catalog_offline「连接 Wi-Fi 后才能获取列表」；sl_catalog_unconfirmed「确认网络后才能获取列表」；sl_installed「已下载 · %1$s」；sl_update「有更新 · %1$s · %2$s」；sl_downloading「正在下载 %1$d%%」；sl_verifying「正在校验…」；sl_failed_download「无法下载，请重试」；sl_failed_verify「校验未通过，未启用」；sl_failed_not_wifi「未连接 Wi-Fi，未下载」；sl_action_update「更新」；sl_note「限速数据来自 OpenStreetMap（© OpenStreetMap 贡献者），按 ODbL 授权提供。点按后才下载，仅在 Wi-Fi 下下载，校验通过后启用。」。
  同日实测后移到「设置 → 按键」（悬浮按钮那一组，开关加下一层）：dev_group_speed_limit 不用了；dev_speed_limit_button_title、dev_speed_limit_button_summary、dev_speed_limit_data_title、dev_speed_limit_data_none、dev_speed_limit_data_some 改名为 set_speed_limit_title、set_speed_limit_summary、set_speed_limit_data_title、set_speed_limit_data_none、set_speed_limit_data_some，文字不变。
- 2026-11-28 批准（项目所有者：「没问题，很好，出alpha版本」；阿拉伯文照写，等审校）哨兵模式的警戒、报警（PR 294，第一步只读取、记录）：
  sentry_status_alert「哨兵模式：警戒」、sentry_status_alarm「哨兵模式：报警」；vi_v_alert「警戒」、vi_v_alarm「报警」。
- 2026-11-28 批准（项目所有者：「可以的，放进来吧」；阿拉伯文照写，等审校）分享到 zeekr.autos（ui-spec §十八「分享码」，PR 293）：
  auto_share_site「分享到 zeekr.autos」；auto_share_site_note「点「分享到 zeekr.autos」后，应用只发送这串分享码（%1$d 个字符），连同建立加密连接约 6 KB 流量。不发送名称、地点、车辆或你的任何信息；zeekr.autos 只保存分享码和被分享的次数。」；auto_share_site_sending「正在分享…」；auto_share_site_done「已分享到 zeekr.autos」；auto_share_site_count「分享成功，当前热度 %1$d」；auto_share_site_failed「无法连接 zeekr.autos，请重试」；auto_share_site_too_often「分享过于频繁，请稍后重试」；auto_share_site_refused「zeekr.autos 未接受这串分享码」。
- 2026-11-28 批准（项目所有者：「文字可以 继续」；阿拉伯文照写，等审校）限速的提示（ui-spec §十五，PR 295，装上这个版本后第一次在主界面时弹一次）：标题用已批的 set_speed_limit_title「悬浮按钮显示限速」；notice_speed_limit_msg「新加坡、马来西亚、香港的用户可以下载限速数据，在悬浮按钮中间显示所在道路的限速。在「设置 → 按键 → 悬浮按钮显示限速」中下载数据并开启。其他国家和地区的用户如需限速数据，请到 GitHub 的 Issues 页面提交需求。↵↵github.com/dts88/zeekr-shortcut-car/issues」（↵ 是换行）；按钮 action_open_settings「打开设置」（同已批的 upd_go_settings）、action_got_it「知道了」。
- 2026-12-01 批准（项目所有者：「文字都okay」）仪表（限速角标、盲区画面上仪表，ui-spec §八、§九，PR 299）：opt_side_view_target_cluster「仪表」/ Cluster / Panel instrumen / لوحة العدادات；
  opt_side_view_target_center_cluster「中控屏和仪表」/ Center screen and cluster / Skrin tengah dan panel instrumen / الشاشة المركزية ولوحة العدادات；
  set_cluster_map_note「需在仪表右侧切换到地图模式才能看到」/ Switch the right side of the cluster to the map to see it /
  Tukar bahagian kanan panel instrumen kepada peta untuk melihatnya / بدّل الجانب الأيمن من لوحة العدادات إلى الخريطة لرؤيتها；
  set_cluster_limit_size_title「仪表上的限速大小（临时）」/ Speed limit size on the cluster (temporary) /
  Saiz had laju pada panel instrumen (sementara) / حجم حد السرعة على لوحة العدادات (مؤقت)；
  改已批的 set_side_view_min_speed_summary：「……该侧盲区指示灯亮时和 HUD、仪表不受此限；0 为不限」/「… or on the HUD or cluster) …」/
  「… atau pada HUD atau panel instrumen) …」/「… ولا على HUD أو لوحة العدادات …」；改已批的 set_speed_limit_summary：
  「按已下载的限速数据，在悬浮按钮中间和仪表上显示所在道路的限速」/ … in the middle of the floating button and on the cluster … /
  … di tengah butang terapung dan pada panel instrumen … / … في وسط الزر العائم وعلى لوحة العدادات …。术语表加「仪表」一行（下面）。
- 2026-12-01 批准（项目所有者：「按照你的建议进行」）后排座位（PR 298）：vi_seat_rear_left「后排左座位」/ Rear left seat /
  Tempat duduk belakang kiri / المقعد الخلفي الأيسر；vi_seat_rear_center「后排中座位」/ Rear center seat / Tempat duduk belakang tengah /
  المقعد الخلفي الأوسط；vi_seat_rear_right「后排右座位」/ Rear right seat / Tempat duduk belakang kanan / المقعد الخلفي الأيمن。
- vi_* 信号名来自实车实测的结论：措辞可以润色，含义必须一字不差。
- 车主定过的文字即使与本规范有出入（如多句不以「。」结尾、个别口语），也不主动改。

### 待项目所有者确认

下面这几条**不在**上面「不改」的单子里：照草稿上了三种语言，项目所有者还没看。
可以照本规范改；项目所有者批了哪一条，就把它移回上面的单子。

- 阿拉伯文全部（values-ar，2026-11-19 草稿：先定术语表和写法，再分块翻译、统一核对）。等母语使用者审校（issue 250 的 mina5500）；改的时候照本规范改，词改了连同 §10 的阿拉伯文一列一起改。
- 2026-12-02 仪表测试图（开发者选项，草稿）：dev_cluster_test_title「仪表测试图」/ Cluster test pattern / Corak ujian panel instrumen /
  نمط اختبار لوحة العدادات；dev_cluster_test_summary「在仪表上显示网格 40 秒（每 100 像素一条线并标坐标，黄框是地图卡的位置）：
  前 20 秒静止，后 20 秒改用不断刷新的画布，和盲区画面一样。停车时用」/ Shows a grid on the cluster for 40 seconds (…): still for
  20 seconds, then 20 seconds on a constantly refreshing canvas, like the blind spot view. Use while parked；
  dev_cluster_test_none「找不到仪表那块屏」/ Cluster display not found。

---

## 10. 术语表

每个概念只用一个叫法。「例外」列之外，不用其他说法。

| 概念 | 中文 | English | Bahasa Melayu | 例外与说明 |
|---|---|---|---|---|
| 录制（动作） | 录制：开始录制、停止录制、录制中、录制中断 | record / recording | rakam / merakam / rakaman | 「录像」不作动词；不用单字「录」 |
| 录像（保存的文件） | 录像；「存储上限」里的「录像」 | recording(s)；与照片并列时 video(s)；Storage caps → Videos | rakaman；与照片并列时 video；Had storan → Video | 「视频」只用于「视频流」「视频流配置」，以及转述手机浏览器的叫法（「图片或视频」） |
| 片段与一次录像 | 片段（量词「段」：每段 3 分钟、第 2 段）；一次从开始到停止的录制 = 录像；回放里切换用「上一条 / 下一条」 | clip；recording；Previous / Next | klip；rakaman；Sebelumnya / Seterusnya | — |
| 丢帧 | 丢帧（录像里少了画面）；U 盘写入速度跟不上 | dropped frames、drop frames；writes too slowly | bingkai tercicir；menulis terlalu perlahan | 不用「掉帧」「卡帧」 |
| 影像 | 影像（录像和照片的合称） | footage | rakaman | 单指一种时写录像或照片；「倒车影像」「泊车影像」是原厂功能名 |
| 照片 | 照片（量词「张」「组」）；「存储上限」里的「照片」 | photo(s)；Storage caps → Photos | foto；Had storan → Foto | 「图片」只指非照片的图像（使用指南插图） |
| 回放 | 回放；页面名：录像回放、照片回放 | playback；页面名 Videos、Photos | main semula；页面名 Video、Foto | 不用「回看」 |
| U 盘 | U 盘；需区分类型时写「U 盘或固态硬盘」 | USB drive | pemacu USB | 不用「录像盘」「固态盘」 |
| 存储位置 / 录像保存在 | 存储位置（设置中选定的 U 盘）；「录像保存在 …」（实际写入的目录，写在选存储位置的框里） | Storage location；Videos are saved in … | Lokasi storan；Video disimpan di … | — |
| 内置存储 | 内置存储 | internal storage | storan dalaman | 解释寿命时写「内置存储的写入寿命有限」；不用「闪存」「车机存储」「内部存储」作名称 |
| 环视 | 环视；技术处：环视合成流；版式：四格显示 / 整幅显示 | surround view（标签 Surround）；composite stream；2×2 grid / full frame | paparan sekeliling（标签 Sekeliling）；strim komposit；grid 2×2 / bingkai penuh | 马来文用 sekeliling，不用 keliling |
| 座舱 | 座舱；前座舱、后座舱 | cabin；front cabin、rear cabin | kabin；kabin depan、kabin belakang | 不用「车厢」；「前排 / 后排」只指座位排 |
| 摄像头 | 摄像头；摄像头映射 | camera；Camera mapping | kamera；Pemetaan kamera | Android 权限名照系统写「相机权限」；关于页致谢原文不动 |
| 路 / 画面 | 量词「路」（4 路、录制 3 路）；指某一路用「该路」「此路画面」；看到的内容叫「画面」 | camera；view | kamera；paparan | 不用「那一路」「换一路」；英文、马来文不用 lane / lorong（lorong 只指车道） |
| 视频流配置 | 视频流配置；入口「编辑视频流配置」；预设：极氪7X（环视）、极氪7X（环视 + 后座舱） | Stream profile；Edit stream profile；Zeekr 7X (surround)、Zeekr 7X (surround + rear cabin) | Profil strim；Edit profil strim；Zeekr 7X (sekeliling)、Zeekr 7X (sekeliling + kabin belakang) | 同一预设在设置列表和状态条上同名；2.20 之前叫「极氪7X（环视 + 前后座舱）」 |
| 超级镜子 | 超级镜子（2.12 起，原「超级后视镜」）；其窗口在本分区内称「窗口」 | Super mirror（句中也大写 S） | Cermin super | 「电子后视镜」只作解释；贴边标签三种语言都写 Super mirror |
| 盲区画面 | 盲区画面（按情境在中控屏或 HUD 上该侧显示侧方摄像头画面的窗口，设置在「超级镜子」分区里；显示位置：中控屏 / HUD / 仪表 / 中控屏和 HUD / 中控屏和仪表） | Blind spot view（句中也大写 B） | Paparan titik buta | 2026-10-17 项目所有者批准；不用「盲区辅助」（原厂功能的名字）、「侧视弹窗」 |
| 转向灯 | 转向灯；打转向灯 | turn signal | lampu isyarat | 双闪见「闪远光 / 双闪」 |
| 盲区指示灯 / 开门预警 | 盲区指示灯（后视镜上那盏灯，开车时旁边有车亮）；开门预警（停车后亮，后视镜上同一盏灯） | blind spot light；door open warning | lampu titik buta；amaran buka pintu | 2026-11-03 加，项目所有者批准；2026-11-04 加的附加项名「盲区提醒」2026-11-09 随附加项去掉；「后视镜」指车外两侧的，英文 side mirror / 马来文 cermin sisi |
| 情境（盲区画面） | 情境：丰富、标准、简洁（盲区画面那一行除「关闭」外的三档：什么情形显示画面，一档包含下一档） | mode：Full、Standard、Minimal | mod：Penuh、Piawai、Minimum | 2026-11-09 加，中文名字是项目所有者定的，2026-11-09 项目所有者批准 |
| 方向标签 | 方向标签（超级镜子窗口左上角那块写着前、后、左、右的标签） | Direction label | Label arah | 2.12 加；标签上的字用「前 / 后 / 左 / 右」（zeekr_lane_*），后座舱写「后座舱」（slot_cabin_rear） |
| 切换范围 | 切换范围（超级镜子在哪几路之间切）：四向、前后、后视 + 后座舱；设置里是「超级镜子」那一行除「关闭」外的三档，不单独成行（2026-11-11） | Views：All four、Front and rear、Rear + rear cabin | Paparan：Empat arah、Depan dan belakang、Belakang + kabin belakang | 2026-10-19 加，取代「只显示前后视」 |
| 悬浮按钮 | 悬浮按钮；按钮大小、按钮透明度、时长文字大小 | floating button；Button opacity | butang terapung；Kelegapan butang | 「悬浮窗」只用于系统权限名「悬浮窗权限」（Overlay / Paparan di atas apl lain） |
| 行驶信息条 | 行驶信息条；仅车辆信号页每行下方的小字可简称「信息条」 | Driving info bar（行下小字 Info bar） | Bar maklumat pemanduan | — |
| 车辆信号（那一页） | 车辆信号（试验性） | Vehicle signals (experimental) | Isyarat kenderaan (percubaan) | 2026-10-23 前叫「系统信息」；说的是车机读得到的那些信号 |
| 车辆状态 / 车辆信号 | 车辆状态（试验性）只作主界面面板的功能名；泛指读到的数据用「车辆信号」 | Vehicle status (experimental)；vehicle signals | Status kenderaan (percubaan)；isyarat kenderaan | — |
| 车机 / 车辆 / 车 | 车机 = 运行本应用的中控主机；车辆 = 整车；单字「车」只在固定词里（下车、锁车、车门、车速、车牌、左舵车） | head unit；vehicle | unit kepala；kenderaan | 休眠、重启、占用摄像头的是车机；日常短语可用 car / kereta（leave the car） |
| 熄屏 / 休眠 | 熄屏、亮屏（屏幕）；休眠、唤醒（车机）；保持唤醒状态（车机，哨兵模式）；熄屏录制（阻止休眠）（开发者选项）；熄屏持续录制（录制）；熄屏后的帧率（熄屏持续录制的下一层） | screen off / on；sleep / wake；keep the head unit awake；Screen-off recording (keep awake)；Keep recording when the screen goes off；Screen-off frame rate | skrin padam / hidup；tidur / bangun；unit kepala kekal berjaga；Rakaman skrin padam (kekal berjaga)；Terus merakam apabila skrin padam；Kadar bingkai skrin padam | 不用「睡」「不让车机睡」；马来文不用 skrin mati |
| 中控屏 | 中控屏（车机的那块屏幕；系统信息页屏幕电源事件 0x20290300 那一行就叫它，值写熄屏 / 亮屏） | Center screen | Skrin tengah | 2.11.2 加；只在要指那块屏幕本身时用，说状态仍用熄屏 / 亮屏 |
| HUD | HUD（抬头显示，投在前挡风玻璃上的那块屏；盲区画面可以投到上面） | HUD | HUD | 2026-10-21 加；三种语言都写 HUD，界面上不写「抬头显示」「平视显示」 |
| 仪表 | 仪表（方向盘后面那块屏；我们只能画在它右侧的导航地图那一块上） | cluster | panel instrumen | 2026-12-01 加，项目所有者批准；不用「仪表盘」「仪表屏」「屏 2」 |
| 主界面 | 主界面；返回主界面 | Main screen；Back to main screen | Skrin utama；Kembali ke skrin utama | 不用「录制界面」 |
| 应用 | 应用；需区分时「本应用」「其他应用」 | app；this app | apl；apl ini | 不用「软件」「程序」（关于页致谢原文除外） |
| 开发者选项 | 开发者选项；条件写「需开启开发者选项」 | developer options | pilihan pembangun | 不用「开发者模式」 |
| 锁定 / 解锁 | 锁定、解锁、已锁定；「受保护」只描述锁定的效果 | lock、unlock、locked；protected | kunci、buka kunci、dikunci；dilindungi | 悬浮按钮的「锁定位置」是另一个概念 |
| 开关与窗口 | 开关：开启 / 关闭（已开启、未开启、需开启「X」）；窗口、页面、文件、应用：打开 / 关闭；紧凑值标签：开 / 关 | turn on / off、On / Off；open / close | hidupkan / matikan、Hidup / Mati；buka / tutup | 马来文开关不用 buka / tutup |
| 手势 | 点击、长按、拖动、滑动（上下滑动 / 左右滑动） | tap、long press、drag、swipe | ketik、tekan lama、seret、leret | 不用「点一下」「划」「单击」 |
| 诊断信息 / 诊断报告 | 诊断信息（设置项与页面）；诊断报告（导出的文件） | Diagnostics；Diagnostics report | Maklumat diagnostik；Laporan diagnostik | — |
| 引用写法 | 「设置 → 通用 → 诊断信息」 | Settings → General → Diagnostics | Tetapan → Umum → Maklumat diagnostik | 见 §5 |
| 开机自启动 | 开机自启动（2.10.4 起含保活，不再有「保持后台运行」） | Start on boot | Mula semasa but | 不用「保活」 |
| 水印 | 时间水印、应用水印、车牌号水印、水印显示录制规格 | stamp：Timestamp、App stamp、Plate number stamp、Include recording specs | tera：Tera masa、Tera nama apl、Tera nombor plat、Sertakan spesifikasi rakaman | 不用「角标」；英文不用 overlay、badge |
| 试验性 | 名称旁的标签「试验性」（4.0 起；以前是功能名后缀「（试验性）」） | Experimental | Percubaan | 不用「实验性」「试验功能」 |
| 鱼眼校正 | 鱼眼校正（按钮与设置项同名）；鱼眼校正方式：直线、宽视野（地平线弯曲）、全圆（直线略弯）；视野角度（超级镜子）、校正视野（界面） | 按钮 Straighten；Fisheye correction、Fisheye projection；Straight lines、Wide (curved horizon)、Full circle (lines slightly curved) | 按钮 Luruskan；Pembetulan mata ikan、Unjuran mata ikan | 英文引用按钮时写 Straighten |
| 闪远光 / 双闪 | 闪远光；双闪（说明文字里可写全称「双闪警示灯」，项目所有者 2026-10-23） | flash-to-pass；hazard lights（值标签 Hazard；设置里的按钮 Hazard lights） | kelip lampu tinggi；lampu kecemasan | — |
| 原厂 | 原厂（原厂 360、原厂界面、原厂行车记录仪） | factory | kilang | 英文不用 stock |
| 挡位 | 挡位 | gear | gear | 不写「档位」；「码率档」的「档」指等级，用字正确 |
| 驾驶座 / 操作按钮 | 驾驶座（一侧）；操作按钮、操作按钮位置 | driver's side；action buttons、Action button side | sebelah pemandu；butang tindakan、Sebelah butang tindakan | 不用「驾驶位」 |
| 自动清理 / 删除 | 自动清理（超出上限或空间不足时应用删除最旧的文件）；删除（用户手动） | automatic cleanup；delete | pembersihan automatik；padam | — |
| 开机 / 启动 | 开机 = 车机开机（开机自启动）；启动 = 应用启动（启动自动录制） | boot（Start on boot）；launch / open（Record on launch） | but（Mula semasa but）；buka（Rakam semasa dibuka） | — |
| 需重启生效 | 重启应用后生效（放在句末） | Takes effect after restarting the app | Berkuat kuasa selepas apl dimulakan semula | — |
| 确认按钮 | 知道了 | Got it | Faham | 不用「我知道了」 |
| 画面调节 | 画面调节；画面调节窗口 | Image adjustment | Pelarasan imej | 不用「亮度 / 降噪调节」 |
| 设置分区与页面 | 4.0 起：录制、存储、超级镜子、盲区画面、按键、通用、更新与关于、开发者选项；页：详细参数、车辆信号、关于与致谢、初始设置（4.0 以前的「悬浮键与灵动贴」「界面」「系统」「检查更新」不再是页名） | Recording、Storage、Super mirror、Blind spot view、Buttons、General、Updates & about、Developer options（草稿） | Rakaman、Storan、Cermin super、Paparan titik buta、Butang、Umum、Kemas kini & perihal、Pilihan pembangun（草稿） | 英文、马来文 4.0 全部做完后统一整理 |
| 灵动贴 | 灵动贴（只有页名里和「悬浮键」连着写，别处的悬浮按钮照旧） | smart button | butang pintar | — |
| 哨兵提醒 | 哨兵提醒（哨兵模式被触发 —— 警戒或报警 —— 时推送到手机的提醒）；手机订阅模式；话题（ntfy 的订阅名）、服务器；订阅（手机扫码收提醒） | Sentry alerts（单条 Sentry alert）；Phone subscription；topic、server；subscribe | Amaran Sentry；Langganan telefon；topik、pelayan；langgan | 2026-11-17 加；「哨兵模式」是原厂功能名，马来文照已有的 Mod Sentry 写 Sentry；ntfy、Telegram 三种语言都照写 |
| 绑定（灵动贴） | 绑定：绑定灵动贴、已绑定 | pair：Pair smart button、paired | pasangkan：Pasangkan butang pintar、dipasangkan | 「连接」只指连上蓝牙的那一下（长按时）；不用「搜索」「登记」「配对」（2026-11-04 加，2026-11-05 项目所有者批准） |
| 概念 | 中文 | English | Bahasa Melayu | العربية | 例外与说明 |
|---|---|---|---|---|---|
| 录制（动作） | 录制：开始录制、停止录制、录制中、录制中断 | record / recording | rakam / merakam / rakaman | التسجيل (يسجّل)؛ بدء التسجيل، إيقاف التسجيل، جارٍ التسجيل، انقطاع التسجيل | 「录像」不作动词；不用单字「录」 |
| 录像（保存的文件） | 录像；「存储上限」里的「录像」 | recording(s)；与照片并列时 video(s)；Storage caps → Videos | rakaman；与照片并列时 video；Had storan → Video | التسجيل (ج. التسجيلات)؛ مع الصور: الفيديو (ج. الفيديوهات)؛ حدود التخزين ← الفيديوهات | 「视频」只用于「视频流」「视频流配置」，以及转述手机浏览器的叫法（「图片或视频」） |
| 片段与一次录像 | 片段（量词「段」：每段 3 分钟、第 2 段）；一次从开始到停止的录制 = 录像；回放里切换用「上一条 / 下一条」 | clip；recording；Previous / Next | klip；rakaman；Sebelumnya / Seterusnya | المقطع (ج. المقاطع؛ مدة كل مقطع 3 دقائق، المقطع 2)؛ التسجيل (من البدء حتى الإيقاف)؛ السابق / التالي | — |
| 丢帧 | 丢帧（录像里少了画面）；U 盘写入速度跟不上 | dropped frames、drop frames；writes too slowly | bingkai tercicir；menulis terlalu perlahan | فقدان الإطارات (قد تُفقد إطارات من التسجيل)؛ الكتابة على محرك أقراص USB بطيئة جدًا | 不用「掉帧」「卡帧」 |
| 影像 | 影像（录像和照片的合称） | footage | rakaman | اللقطات (التسجيلات والصور معًا) | 单指一种时写录像或照片；「倒车影像」「泊车影像」是原厂功能名 |
| 照片 | 照片（量词「张」「组」）；「存储上限」里的「照片」 | photo(s)；Storage caps → Photos | foto；Had storan → Foto | الصورة (ج. الصور)؛ حدود التخزين ← الصور | 「图片」只指非照片的图像（使用指南插图） |
| 回放 | 回放；页面名：录像回放、照片回放 | playback；页面名 Videos、Photos | main semula；页面名 Video、Foto | صفحتا الفيديوهات والصور؛ اسما الصفحتين: الفيديوهات، الصور؛ تشغيل المقطع | 不用「回看」 |
| U 盘 | U 盘；需区分类型时写「U 盘或固态硬盘」 | USB drive | pemacu USB | محرك أقراص USB (ج. محركات أقراص USB)؛ عند التمييز: محرك أقراص USB أو قرص SSD | 不用「录像盘」「固态盘」 |
| 存储位置 / 录像保存在 | 存储位置（设置中选定的 U 盘）；「录像保存在 …」（实际写入的目录，写在选存储位置的框里） | Storage location；Videos are saved in … | Lokasi storan；Video disimpan di … | موقع التخزين؛ تُحفظ الفيديوهات في … | — |
| 内置存储 | 内置存储 | internal storage | storan dalaman | وحدة التخزين الداخلية | 解释寿命时写「内置存储的写入寿命有限」；不用「闪存」「车机存储」「内部存储」作名称 |
| 环视 | 环视；技术处：环视合成流；版式：四格显示 / 整幅显示 | surround view（标签 Surround）；composite stream；2×2 grid / full frame | paparan sekeliling（标签 Sekeliling）；strim komposit；grid 2×2 / bingkai penuh | الرؤية المحيطة (والتسمية المختصرة كذلك)؛ تقنيًا: التدفق المُركّب؛ التخطيط: شبكة 2×2 / إطار كامل | 马来文用 sekeliling，不用 keliling |
| 座舱 | 座舱；前座舱、后座舱 | cabin；front cabin、rear cabin | kabin；kabin depan、kabin belakang | المقصورة؛ المقصورة الأمامية، المقصورة الخلفية | 不用「车厢」；「前排 / 后排」只指座位排 |
| 摄像头 | 摄像头；摄像头映射 | camera；Camera mapping | kamera；Pemetaan kamera | الكاميرا (ج. الكاميرات)؛ تعيين الكاميرات | Android 权限名照系统写「相机权限」；关于页致谢原文不动 |
| 路 / 画面 | 量词「路」（4 路、录制 3 路）；指某一路用「该路」「此路画面」；看到的内容叫「画面」 | camera；view | kamera；paparan | كاميرا (4 كاميرات، تسجيل 3 كاميرات)؛ هذه الكاميرا، صورة هذه الكاميرا؛ الاتجاه: الرؤية الأمامية / الخلفية / اليسرى / اليمنى؛ ما يظهر: الصورة | 不用「那一路」「换一路」；英文、马来文不用 lane / lorong（lorong 只指车道） |
| 视频流配置 | 视频流配置；入口「编辑视频流配置」；预设：极氪7X（环视）、极氪7X（环视 + 后座舱） | Stream profile；Edit stream profile；Zeekr 7X (surround)、Zeekr 7X (surround + rear cabin) | Profil strim；Edit profil strim；Zeekr 7X (sekeliling)、Zeekr 7X (sekeliling + kabin belakang) | ملف تعريف التدفق؛ تعديل ملف تعريف التدفق؛ Zeekr 7X (الرؤية المحيطة)، Zeekr 7X (الرؤية المحيطة + المقصورة الخلفية) | 同一预设在设置列表和状态条上同名；2.20 之前叫「极氪7X（环视 + 前后座舱）」 |
| 超级镜子 | 超级镜子（2.12 起，原「超级后视镜」）；其窗口在本分区内称「窗口」 | Super mirror（句中也大写 S） | Cermin super | المرآة الفائقة؛ نافذتها في هذا القسم: النافذة | 「电子后视镜」只作解释；贴边标签三种语言都写 Super mirror |
| 盲区画面 | 盲区画面（按情境在中控屏或 HUD 上该侧显示侧方摄像头画面的窗口，设置在「超级镜子」分区里；显示位置：中控屏 / HUD / 仪表 / 中控屏和 HUD / 中控屏和仪表） | Blind spot view（句中也大写 B） | Paparan titik buta | رؤية النقطة العمياء؛ مكان العرض: الشاشة المركزية / HUD / لوحة العدادات / الشاشة المركزية وHUD / الشاشة المركزية ولوحة العدادات | 2026-10-17 项目所有者批准；不用「盲区辅助」（原厂功能的名字）、「侧视弹窗」 |
| 转向灯 | 转向灯；打转向灯 | turn signal | lampu isyarat | إشارة الانعطاف؛ تشغيل إشارة الانعطاف | 双闪见「闪远光 / 双闪」 |
| 盲区指示灯 / 开门预警 | 盲区指示灯（后视镜上那盏灯，开车时旁边有车亮）；开门预警（停车后亮，后视镜上同一盏灯） | blind spot light；door open warning | lampu titik buta；amaran buka pintu | مؤشر النقطة العمياء؛ تحذير فتح الباب | 2026-11-03 加，项目所有者批准；2026-11-04 加的附加项名「盲区提醒」2026-11-09 随附加项去掉；「后视镜」指车外两侧的，英文 side mirror / 马来文 cermin sisi |
| 情境（盲区画面） | 情境：丰富、标准、简洁（盲区画面那一行除「关闭」外的三档：什么情形显示画面，一档包含下一档） | mode：Full、Standard、Minimal | mod：Penuh、Piawai、Minimum | الوضع: كامل، قياسي، مبسّط | 2026-11-09 加，中文名字是项目所有者定的，2026-11-09 项目所有者批准 |
| 方向标签 | 方向标签（超级镜子窗口左上角那块写着前、后、左、右的标签） | Direction label | Label arah | تسمية الاتجاه؛ النص عليها: الأمام / الخلف / اليسار / اليمين؛ المقصورة الخلفية | 2.12 加；标签上的字用「前 / 后 / 左 / 右」（zeekr_lane_*），后座舱写「后座舱」（slot_cabin_rear） |
| 切换范围 | 切换范围（超级镜子在哪几路之间切）：四向、前后、后视 + 后座舱；设置里是「超级镜子」那一行除「关闭」外的三档，不单独成行（2026-11-11） | Views：All four、Front and rear、Rear + rear cabin | Paparan：Empat arah、Depan dan belakang、Belakang + kabin belakang | نطاق التبديل: الاتجاهات الأربعة، الأمام والخلف، الخلف + المقصورة الخلفية | 2026-10-19 加，取代「只显示前后视」 |
| 悬浮按钮 | 悬浮按钮；按钮大小、按钮透明度、时长文字大小 | floating button；Button opacity | butang terapung；Kelegapan butang | الزر العائم؛ حجم الزر، عتامة الزر، حجم نص المدة | 「悬浮窗」只用于系统权限名「悬浮窗权限」（Overlay / Paparan di atas apl lain） |
| 行驶信息条 | 行驶信息条；仅车辆信号页每行下方的小字可简称「信息条」 | Driving info bar（行下小字 Info bar） | Bar maklumat pemanduan | شريط معلومات القيادة؛ تحت كل صف في صفحة إشارات السيارة فقط: شريط المعلومات | — |
| 车辆信号（那一页） | 车辆信号（试验性） | Vehicle signals (experimental) | Isyarat kenderaan (percubaan) | إشارات السيارة (تجريبي) | 2026-10-23 前叫「系统信息」；说的是车机读得到的那些信号 |
| 车辆状态 / 车辆信号 | 车辆状态（试验性）只作主界面面板的功能名；泛指读到的数据用「车辆信号」 | Vehicle status (experimental)；vehicle signals | Status kenderaan (percubaan)；isyarat kenderaan | حالة السيارة (تجريبي)، اسم لوحة الواجهة الرئيسية فقط؛ إشارات السيارة للبيانات المقروءة عمومًا | — |
| 车机 / 车辆 / 车 | 车机 = 运行本应用的中控主机；车辆 = 整车；单字「车」只在固定词里（下车、锁车、车门、车速、车牌、左舵车） | head unit；vehicle | unit kepala；kenderaan | نظام المعلومات والترفيه (الجهاز الذي يعمل عليه التطبيق)؛ السيارة (المركبة كلها، وفي العبارات الثابتة: مغادرة السيارة، باب السيارة، سرعة السيارة، رقم اللوحة) | 休眠、重启、占用摄像头的是车机；日常短语可用 car / kereta（leave the car） |
| 熄屏 / 休眠 | 熄屏、亮屏（屏幕）；休眠、唤醒（车机）；保持唤醒状态（车机，哨兵模式）；熄屏录制（阻止休眠）（开发者选项）；熄屏持续录制（录制）；熄屏后的帧率（熄屏持续录制的下一层） | screen off / on；sleep / wake；keep the head unit awake；Screen-off recording (keep awake)；Keep recording when the screen goes off；Screen-off frame rate | skrin padam / hidup；tidur / bangun；unit kepala kekal berjaga；Rakaman skrin padam (kekal berjaga)；Terus merakam apabila skrin padam；Kadar bingkai skrin padam | انطفاء الشاشة / إضاءة الشاشة (القيمتان: مطفأة / مضاءة)؛ السكون / الاستيقاظ (نظام المعلومات والترفيه)؛ إبقاء نظام المعلومات والترفيه نشطًا (وضع الحراسة)؛ التسجيل عند انطفاء الشاشة (منع السكون) (خيارات المطوّرين)؛ متابعة التسجيل عند انطفاء الشاشة؛ معدل الإطارات عند انطفاء الشاشة | 不用「睡」「不让车机睡」；马来文不用 skrin mati |
| 中控屏 | 中控屏（车机的那块屏幕；系统信息页屏幕电源事件那一行就叫它，值写熄屏 / 亮屏） | Center screen | Skrin tengah | الشاشة المركزية | 2.11.2 加；只在要指那块屏幕本身时用，说状态仍用熄屏 / 亮屏 |
| HUD | HUD（抬头显示，投在前挡风玻璃上的那块屏；盲区画面可以投到上面） | HUD | HUD | HUD | 2026-10-21 加；三种语言都写 HUD，界面上不写「抬头显示」「平视显示」 |
| 仪表 | 仪表（方向盘后面那块屏；我们只能画在它右侧的导航地图那一块上） | cluster | panel instrumen | لوحة العدادات | 2026-12-01 加，项目所有者批准；不用「仪表盘」「仪表屏」「屏 2」 |
| 主界面 | 主界面；返回主界面 | Main screen；Back to main screen | Skrin utama；Kembali ke skrin utama | الواجهة الرئيسية؛ العودة إلى الواجهة الرئيسية | 不用「录制界面」 |
| 应用 | 应用；需区分时「本应用」「其他应用」 | app；this app | apl；apl ini | التطبيق؛ هذا التطبيق، التطبيقات الأخرى | 不用「软件」「程序」（关于页致谢原文除外） |
| 开发者选项 | 开发者选项；条件写「需开启开发者选项」 | developer options | pilihan pembangun | خيارات المطوّرين؛ يتطلب تشغيل خيارات المطوّرين | 不用「开发者模式」 |
| 锁定 / 解锁 | 锁定、解锁、已锁定；「受保护」只描述锁定的效果 | lock、unlock、locked；protected | kunci、buka kunci、dikunci；dilindungi | قفل، إلغاء القفل، مقفل؛ محمي (لوصف أثر القفل فقط) | 悬浮按钮的「锁定位置」是另一个概念 |
| 开关与窗口 | 开关：开启 / 关闭（已开启、未开启、需开启「X」）；窗口、页面、文件、应用：打开 / 关闭；紧凑值标签：开 / 关 | turn on / off、On / Off；open / close | hidupkan / matikan、Hidup / Mati；buka / tutup | المفاتيح: تشغيل / إيقاف (القيم: تشغيل / إيقاف؛ يتطلب تشغيل X)؛ النوافذ والصفحات والملفات والتطبيق: فتح / إغلاق؛ القيم المختصرة: تشغيل / إيقاف | 马来文开关不用 buka / tutup |
| 手势 | 点击、长按、拖动、滑动（上下滑动 / 左右滑动） | tap、long press、drag、swipe | ketik、tekan lama、seret、leret | النقر (انقر على)، النقر مع الاستمرار، السحب (اسحب)، التمرير (مرّر لأعلى أو لأسفل، مرّر لليمين أو لليسار) | 不用「点一下」「划」「单击」 |
| 诊断信息 / 诊断报告 | 诊断信息（设置项与页面）；诊断报告（导出的文件） | Diagnostics；Diagnostics report | Maklumat diagnostik；Laporan diagnostik | معلومات التشخيص (الإعداد والصفحة)؛ تقرير التشخيص (الملف المُصدَّر) | — |
| 引用写法 | 「设置 → 通用 → 诊断信息」 | Settings → General → Diagnostics | Tetapan → Umum → Maklumat diagnostik | الإعدادات ← عام ← معلومات التشخيص | 见 §5 |
| 开机自启动 | 开机自启动（2.10.4 起含保活，不再有「保持后台运行」） | Start on boot | Mula semasa but | التشغيل التلقائي | 不用「保活」 |
| 水印 | 时间水印、应用水印、车牌号水印、水印显示录制规格 | stamp：Timestamp、App stamp、Plate number stamp、Include recording specs | tera：Tera masa、Tera nama apl、Tera nombor plat、Sertakan spesifikasi rakaman | الختم: الختم الزمني، ختم التطبيق، ختم رقم اللوحة، تضمين مواصفات التسجيل | 不用「角标」；英文不用 overlay、badge |
| 试验性 | 名称旁的标签「试验性」（4.0 起；以前是功能名后缀「（试验性）」） | Experimental | Percubaan | تجريبي | 不用「实验性」「试验功能」 |
| 鱼眼校正 | 鱼眼校正（按钮与设置项同名）；鱼眼校正方式：直线、宽视野（地平线弯曲）、全圆（直线略弯）；视野角度（超级镜子）、校正视野（界面） | 按钮 Straighten；Fisheye correction、Fisheye projection；Straight lines、Wide (curved horizon)、Full circle (lines slightly curved) | 按钮 Luruskan；Pembetulan mata ikan、Unjuran mata ikan | تصحيح عين السمكة (الإعداد؛ نص الزر: تصحيح)؛ طريقة تصحيح عين السمكة: خطوط مستقيمة، واسع (أفق منحنٍ)، دائرة كاملة (خطوط منحنية قليلًا)؛ مجال الرؤية (المرآة الفائقة)، مجال الرؤية بعد التصحيح | 英文引用按钮时写 Straighten |
| 闪远光 / 双闪 | 闪远光；双闪（说明文字里可写全称「双闪警示灯」，项目所有者 2026-10-23） | flash-to-pass；hazard lights（值标签 Hazard；设置里的按钮 Hazard lights） | kelip lampu tinggi；lampu kecemasan | وميض الضوء العالي؛ أضواء الطوارئ (القيمة المختصرة: الطوارئ؛ الخيار في الإعدادات: أضواء الطوارئ) | — |
| 原厂 | 原厂（原厂 360、原厂界面、原厂行车记录仪） | factory | kilang | الأصلي / الأصلية: رؤية 360 الأصلية، الشاشات الأصلية، كاميرا لوحة القيادة الأصلية | 英文不用 stock |
| 挡位 | 挡位 | gear | gear | ناقل الحركة (وضعه: P / R / N / D)؛ تبديل التروس: ترس أعلى / ترس أدنى | 不写「档位」；「码率档」的「档」指等级，用字正确 |
| 驾驶座 / 操作按钮 | 驾驶座（一侧）；操作按钮、操作按钮位置 | driver's side；action buttons、Action button side | sebelah pemandu；butang tindakan、Sebelah butang tindakan | جهة السائق؛ أزرار الإجراءات، جهة أزرار الإجراءات | 不用「驾驶位」 |
| 自动清理 / 删除 | 自动清理（超出上限或空间不足时应用删除最旧的文件）；删除（用户手动） | automatic cleanup；delete | pembersihan automatik；padam | التنظيف التلقائي (يحذف التطبيق أقدم الملفات عند تجاوز الحد أو نفاد المساحة)؛ الحذف (يدويًا) | — |
| 开机 / 启动 | 开机 = 车机开机（开机自启动）；启动 = 应用启动（启动自动录制） | boot（Start on boot）；launch / open（Record on launch） | but（Mula semasa but）；buka（Rakam semasa dibuka） | بدء التشغيل = تشغيل نظام المعلومات والترفيه (التشغيل التلقائي)؛ فتح التطبيق (التسجيل عند فتح التطبيق) | — |
| 需重启生效 | 重启应用后生效（放在句末） | Takes effect after restarting the app | Berkuat kuasa selepas apl dimulakan semula | يسري بعد إعادة تشغيل التطبيق (في آخر الجملة) | — |
| 确认按钮 | 知道了 | Got it | Faham | حسنًا | 不用「我知道了」 |
| 前台 / 后台 | 前台、后台；人按的：隐藏到后台；应用自己退的：自动返回后台（回到前台的提示：它从后台来）；在后台运行 | foreground / background；Hide to background；returns to the background；Running in the background | latar depan / latar belakang；Sembunyi ke latar belakang；kembali ke latar belakang；Berjalan di latar belakang | المقدمة / الخلفية؛ النقل إلى الخلفية؛ سيعود إلى الخلفية؛ يعمل في الخلفية | 2026-11-21 加；不用「拉起」「退回」「切到后台」 |
| 画面调节 | 画面调节；画面调节窗口 | Image adjustment | Pelarasan imej | ضبط الصورة؛ نافذة ضبط الصورة | 不用「亮度 / 降噪调节」 |
| 设置分区与页面 | 4.0 起：录制、存储、超级镜子、盲区画面、按键、通用、更新与关于、开发者选项；页：详细参数、车辆信号、关于与致谢、初始设置（4.0 以前的「悬浮键与灵动贴」「界面」「系统」「检查更新」不再是页名） | Recording、Storage、Super mirror、Blind spot view、Buttons、General、Updates & about、Developer options（草稿） | Rakaman、Storan、Cermin super、Paparan titik buta、Butang、Umum、Kemas kini & perihal、Pilihan pembangun（草稿） | التسجيل، التخزين، المرآة الفائقة، رؤية النقطة العمياء، الأزرار، عام، التحديثات وحول التطبيق، خيارات المطوّرين؛ الصفحات: الإعدادات التفصيلية، إشارات السيارة، حول التطبيق وشكر وتقدير، الإعداد الأولي | 英文、马来文 4.0 全部做完后统一整理 |
| 灵动贴 | 灵动贴（只有页名里和「悬浮键」连着写，别处的悬浮按钮照旧） | smart button | butang pintar | الزر الذكي (ج. الأزرار الذكية) | — |
| 绑定（灵动贴） | 绑定：绑定灵动贴、已绑定 | pair：Pair smart button、paired | pasangkan：Pasangkan butang pintar、dipasangkan | الإقران: إقران زر ذكي، مقترن | 「连接」只指连上蓝牙的那一下（长按时）；不用「搜索」「登记」「配对」（2026-11-04 加，2026-11-05 项目所有者批准） |
| 分享码 | 分享码（一串码就是一条自动化，显示时 4 个一组）；分享这条自动化、输入分享码 | share code：Share this automation、Enter share code | kod kongsi：Kongsi automasi ini、Masukkan kod kongsi | رمز المشاركة: مشاركة هذه الأتمتة، إدخال رمز المشاركة | 2026-11-27 加，项目所有者批准；不用「口令」「代码」「编码」 |
| 限速数据 | 限速数据（按国家和地区下载的限速包）；限速（开发者选项的组名）；悬浮按钮显示限速 | speed limit data；Speed limits；Show speed limit on floating button | data had laju；Had laju；Tunjukkan had laju pada butang terapung | بيانات حدود السرعة؛ حدود السرعة؛ عرض حد السرعة على الزر العائم | 数据来自 OpenStreetMap，署名「© OpenStreetMap 贡献者」、ODbL |
