# 实验四 Android Intent —— 移动软件开发实验四

| 项目 | 内容 |
|---|---|
| 项目名 | Experiment04（图片选择 + Intent 工具箱） |
| 被评阅人 | 张家颖　121052024134 |
| 运行环境 | Android Studio 2025.1 / Gradle 9.8 / AGP 9.3 / JDK 25（IDE 自带 JBR）/ compileSdk 37 / minSdk 33 |
| 调试设备 | Pixel 7 模拟器（1080×2400，Android 15） |

工程里只有两个界面：一个是实验一的"图片选择与预览"，一个是实验二的"Intent 工具箱"（从第一个界面右上角进去）。两边都是自绘顶栏，配色沿用讲义参考图的青色系；`AndroidManifest.xml` 里**一条权限都没申请**，原因写在第二章末尾。

下面所有截图都是在 Pixel 7 模拟器上实拍，尺寸 1080×2400。

---

## 一、实验目的

1. 掌握用 `ActivityResultContracts.PickVisualMedia` 调用系统照片选择器，拿到选中图片的 `Uri`。
2. 掌握把选择器返回的临时授权 Uri 复制成应用私有文件的做法，并能采样解码、控制预览内存。
3. 理解隐式 Intent 的组成：不写包名类名，只给 `action` + `data` + 附带数据，由系统匹配应用。
4. 掌握七种常见隐式 Intent：打开网页、拨号、发短信、看地图、写邮件、分享文本、打开设置。
5. 掌握 `ActivityNotFoundException` 的处理，让"设备上没有能处理的应用"变成一个提示而不是闪退。

---

## 二、功能

| 编号 | 功能 | 归属 | 一句话说明 |
|---|---|---|---|
| A | 图片选择与预览 | 实验一 | 点按钮拉起系统照片选择器，选中即铺满预览区；再点一次可换图 |
| A1 | 重启后恢复上次预览 | 实验一（增强） | 选中后复制到应用私有目录并记下路径，下次打开直接显示 |
| B1 | 打开网页 | 实验二 | `ACTION_VIEW` + 师大官网地址，交给系统挑浏览器 |
| B2 | 打开拨号界面 | 实验二 | `ACTION_DIAL` + `tel:10086`，号码已填但不拨出 |
| B3 | 编辑短信 | 实验二 | `ACTION_SENDTO` + `smsto:10086`，正文已预填 |
| B4 | 打开地图 | 实验二 | `ACTION_VIEW` + `geo:` 经纬度和地名，地图应用里直接搜 |
| B5 | 编辑邮件 | 实验二 | `ACTION_SENDTO` + `mailto:`，收件人、主题、正文都已预填 |
| B6 | 分享文本 | 实验二 | `ACTION_SEND` + `createChooser`，弹系统分享面板 |
| B7 | 打开系统设置 | 实验二 | `Settings.ACTION_SETTINGS` 进入设备设置首页 |
| C | 目标应用缺失时的提示 | 实验二（增强） | 统一入口捕获 `ActivityNotFoundException`，弹一句"没有能处理…的应用"，不让应用崩掉 |

---

## 三、实验一：图片选择与预览

### 3.1 要做成什么样

进去先是一块空的预览区，中间一句"暂无图片"，下面一个"选择图片"按钮。点按钮不能自己弹相册界面，要拉起**系统**的照片选择器；选完回到本页面，图片铺满预览区，按钮文案变成"重新选择"。再点一次能换一张，预览跟着刷新。

> **【截图 01】空态：等着你选图**

<img src="docs/screenshots/01-photo-empty.png" alt="空态" height="600" />

> **【截图 02】系统照片选择器（Photo Picker）**

<img src="docs/screenshots/02-photo-picker.png" alt="系统照片选择器" height="600" />

> **【截图 03】选中后返回，图片铺满预览区**

<img src="docs/screenshots/03-photo-selected.png" alt="选中预览" height="600" />

> **【截图 04】再选一次换成另一张，预览已更新**

<img src="docs/screenshots/04-photo-reselected.png" alt="再次选择后更新" height="600" />

### 3.2 怎么做的

1. 拉起选择器用的是 `ActivityResultContracts.PickVisualMedia()`，Android 13 及以上走系统原生的 Photo Picker，低版本由 AndroidX 自动回落到文件选择器，一行代码两种设备都能跑。
2. 结果回调里拿到的只是一个 `Uri`，真正的图片数据还在相册里。这边选完立刻把内容复制一份到 `filesDir/picked/current.jpg`，之后所有显示都读这个副本。
3. 路径写进 `SharedPreferences`，`onCreate` 时读回来恢复，避免每次打开都是空页面。
4. 显示前用 `decodeSampled()` 采样解码，长边控制在 1080，否则一张 50MP 的照片直接铺进去很容易内存不够。

**拉起和接收结果：**

```kotlin
// 系统照片选择器：Android 13+ 走原生 Photo Picker，低版本自动回落到文件选择器
private val pickImage = registerForActivityResult(
    ActivityResultContracts.PickVisualMedia()
) { uri: Uri? ->
    if (uri != null) showPicked(uri)           // 点了取消时 uri 为 null，什么都不做
}

// 触发
btnPick.setOnClickListener {
    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
}
```

**把 Uri 变成自己的一份副本：**

```kotlin
/** 拿到选择器返回的 Uri：先复制到私有目录，再解码显示 */
private fun showPicked(uri: Uri) {
    val target = File(File(filesDir, "picked").apply { mkdirs() }, "current.jpg")
    val copied = try {
        contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target
    } catch (e: Exception) {
        null
    }
    // 复制失败（源文件被删、空间不足）不能当成成功，直接提示重选
    if (copied == null || copied.length() == 0L) {
        Toast.makeText(this, R.string.pick_failed, Toast.LENGTH_SHORT).show()
        return
    }
    getSharedPreferences(PREFS, MODE_PRIVATE)
        .edit().putString(KEY_PATH, copied.absolutePath).apply()
    showLocal(copied)
}
```

**两遍解码，先量尺寸再决定采样率：**

```kotlin
private fun decodeSampled(file: File, maxSide: Int): Bitmap? {
    // 第一遍：只读宽高，不分配像素内存
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    // 采样率必须是 2 的幂，按"缩小一半还比目标大"来翻倍
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) {
        sample *= 2
    }
    // 第二遍：按采样率真正解码
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
}
```

**重启后恢复上次那张：**

```kotlin
private fun restoreLast() {
    val path = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_PATH, null) ?: return
    val file = File(path)
    if (file.exists()) showLocal(file)   // 文件被系统清理过就不显示，回到空态
}
```

### 3.3 为什么不做成"自己写个相册列表"

讲义的要求是"调用系统提供的图片选择器"，这里就严格按这个来：自己读相册就得申请 `READ_MEDIA_IMAGES`，还得自己做网格、分页、加载缩略图，既多余又把权限范围放大了。交给 Photo Picker 之后，应用只拿到用户亲手点的那一张的读取授权，其他照片一律看不见——这正是 Android 13 起推"媒体访问隐私保护"的原因，也顺便让 `AndroidManifest.xml` 里一条权限都不用写。

至于为什么要复制副本，而不是直接 `setImageURI(uri)`：选择器给的读取授权是临时的，本页面活着的这段时间能用，进程一死、或者切到别的界面再回来，这个 Uri 就可能读不出东西了。复制一份到 `filesDir` 之后，这张图就是应用自己的私有文件，不再依赖授权，也顺带解决了"重启后恢复"。

---

## 四、实验二：Intent 工具箱

### 4.1 七个按钮

主页面顶栏右上角那个小字"工具箱"就是入口，点进去是七个按钮的页面，底部一行灰字说明"只打开界面、不直接执行"。

> **【截图 05】工具箱全貌**

<img src="docs/screenshots/05-toolbox.png" alt="Intent 工具箱" height="600" />

七个按钮发出去的都是**隐式 Intent**：只声明"我要做什么"（action + data + 附带数据），不写包名也不写类名，具体由系统在已安装的应用里挑一个来响应。

| 按钮 | Action | Data / 关键 Extra | 落到哪个界面 |
|---|---|---|---|
| 打开网页 | `ACTION_VIEW` | `https://www.fjnu.edu.cn` | 浏览器（截图里是 Chrome） |
| 打开拨号界面 | `ACTION_DIAL` | `tel:10086` | 拨号盘，号码已预填 |
| 编辑短信 | `ACTION_SENDTO` | `smsto:10086` + `sms_body` | 短信会话页，正文已预填 |
| 打开地图 | `ACTION_VIEW` | `geo:26.0460,119.2060?q=福建师范大学` | 地图应用，按地名搜索 |
| 编辑邮件 | `ACTION_SENDTO` | `mailto:` 地址 + `EXTRA_SUBJECT` / `EXTRA_TEXT` | 邮件应用写信页 |
| 分享文本 | `ACTION_SEND` | `type=text/plain` + `EXTRA_TEXT` + `createChooser` | 系统分享面板 |
| 打开系统设置 | `ACTION_SETTINGS` | 无 | 设备设置首页 |

> **【截图 06】B1 打开网页：Chrome 载入师大官网**

<img src="docs/screenshots/06-intent-web.png" alt="打开网页" height="600" />

> **【截图 07】B2 打开拨号界面：10086 已填进拨号盘，没有拨出**

<img src="docs/screenshots/07-intent-dial.png" alt="打开拨号界面" height="600" />

> **【截图 08】B3 编辑短信：收件人和正文都已预填**

<img src="docs/screenshots/08-intent-sms.png" alt="编辑短信" height="600" />

> **【截图 09】B4 打开地图：地名已传进搜索框**

<img src="docs/screenshots/09-intent-map.png" alt="打开地图" height="600" />

> **【截图 10】B5 编辑邮件：Gmail 被拉起（模拟器未登录邮箱，先停在添加账号页）**

<img src="docs/screenshots/10-intent-mail.png" alt="编辑邮件" height="600" />

> **【截图 11】B6 分享文本：系统分享面板，带上了要分享的那句话**

<img src="docs/screenshots/11-intent-share.png" alt="分享文本" height="600" />

> **【截图 12】B7 打开系统设置**

<img src="docs/screenshots/12-intent-settings.png" alt="打开系统设置" height="600" />

### 4.2 怎么做的

七个按钮的写法其实只有一句差别，就是 action 和 data 不同。为了不把 try/catch 重复七遍，做了一个统一入口 `launch(intent, label)`：所有按钮都通过它启动，异常在这里一次处理完。

```kotlin
/**
 * 统一的启动入口。隐式 Intent 不保证设备上一定有应用能接：
 * 没有匹配时会抛 ActivityNotFoundException，这里接住并给出提示，避免应用直接崩掉。
 */
private fun launch(intent: Intent, label: String) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "这台设备上没有能处理「$label」的应用", Toast.LENGTH_SHORT).show()
    }
}
```

七个按钮的实现（`IntentToolboxActivity.kt`）：

```kotlin
/** 打开网页：ACTION_VIEW + https 地址，交给系统挑浏览器 */
private fun openWeb() {
    launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.fjnu.edu.cn")), "打开网页")
}

/** 打开拨号界面：ACTION_DIAL 只把号码填进拨号盘，不会直接拨出去（真拨号是 ACTION_CALL） */
private fun openDial() {
    launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:10086")), "打开拨号界面")
}

/** 编辑短信：ACTION_SENDTO + smsto:，再用 sms_body 预填正文 */
private fun editSms() {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:10086"))
    intent.putExtra("sms_body", "老师好，这是我用隐式 Intent 预填的短信内容。")
    launch(intent, "编辑短信")
}

/** 打开地图：geo:纬度,经度?q=地名，由地图应用解析定位 */
private fun openMap() {
    launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:26.0460,119.2060?q=福建师范大学")), "打开地图")
}

/** 编辑邮件：ACTION_SENDTO + mailto:，主题与正文用 EXTRA_SUBJECT / EXTRA_TEXT 预填 */
private fun editMail() {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:121052024134@student.fjnu.edu.cn"))
    intent.putExtra(Intent.EXTRA_SUBJECT, "实验四 Android Intent 实验")
    intent.putExtra(Intent.EXTRA_TEXT, "老师好，附件是实验四的工程与学习笔记。")
    launch(intent, "编辑邮件")
}

/** 分享文本：ACTION_SEND + MIME 类型，用 createChooser 弹出系统分享面板 */
private fun shareText() {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "我在做移动软件开发实验四：Android Intent。")
    }
    startActivity(Intent.createChooser(send, "分享到"))
}

/** 打开系统设置：ACTION_SETTINGS 直接进入设备设置首页 */
private fun openSettings() {
    launch(Intent(Settings.ACTION_SETTINGS), "打开系统设置")
}
```

监听部分就是七行 `setOnClickListener`，把按钮和上面七个函数对上：

```kotlin
findViewById<MaterialButton>(R.id.btn_web).setOnClickListener { openWeb() }
findViewById<MaterialButton>(R.id.btn_dial).setOnClickListener { openDial() }
findViewById<MaterialButton>(R.id.btn_sms).setOnClickListener { editSms() }
findViewById<MaterialButton>(R.id.btn_map).setOnClickListener { openMap() }
findViewById<MaterialButton>(R.id.btn_mail).setOnClickListener { editMail() }
findViewById<MaterialButton>(R.id.btn_share).setOnClickListener { shareText() }
findViewById<MaterialButton>(R.id.btn_settings).setOnClickListener { openSettings() }
```

### 4.3 几个参数为什么这么选

**拨号用 `ACTION_DIAL` 而不是 `ACTION_CALL`。** `ACTION_CALL` 会直接拨出去，必须带 `CALL_PHONE` 权限，很多机型上还得再弹一次系统确认；`ACTION_DIAL` 只是把号码填进拨号盘，用户自己按绿色的拨号键才算真的打，既符合"填号不拨号"的要求，也不用申请任何权限。

**短信用 `ACTION_SENDTO` + `smsto:`，不用 `ACTION_SEND` + `vnd.android-dir/mms-sms`。** 后者是老写法，在新版系统上已经不保证能匹配到短信应用；`ACTION_SENDTO` 配 `smsto:` 是现在的标准做法。正文用 `sms_body` 这个 extra 预填，虽然它不是 `Intent` 里的常量，但各家的短信应用都认这个名字。

**地图用 `geo:` 而不是 `google.navigation:`。** `geo:纬度,经度?q=地名` 是 Android 的通用地理 URI，Google 地图、高德、百度都能解析；`q=` 后面的地名会直接填进搜索框。截图里能看到"福建师范大学"已经进了搜索框，模拟器没有外网所以地图瓦片加载不出来，弹了网络提示——这是环境的问题，不是 Intent 没生效。

**分享必须套 `createChooser`。** 直接 `startActivity(ACTION_SEND)` 的时候，如果设备上只有一个能接的应用，系统会直接跳过去，用户没有"选谁"的机会；套一层 `createChooser` 才会稳定弹出分享面板，标题"分享到"也能自定义。

**邮件用 `ACTION_SENDTO` + `mailto:`。** 主题和正文分别用 `EXTRA_SUBJECT`、`EXTRA_TEXT`，这是邮件应用公认的两个 key。这台模拟器上的 Gmail 没有登录任何账号，所以拉起后停在"添加邮箱地址"的引导页（截图 10），换到登录过邮箱的真机上就是正常的写信页，收件人、主题、正文都已经填好。

### 4.4 异常提示

**隐式 Intent 最容易被忽略的一点是：它可能没有接收者。** 设备上没装浏览器、没装地图、系统被裁剪过，`startActivity` 就会抛 `ActivityNotFoundException`，什么都不做的话应用直接闪退。所以统一入口里必须接住它。

为了验证这条真的会弹，把模拟器上的 Gmail 临时停用（`pm disable-user com.google.android.gm`），再点"编辑邮件"，得到的就是下面这张：提示气泡里写着"这台设备上没有能处理「编辑邮件」的应用"，应用本身好好地留在工具箱页面。

> **【截图 13】目标应用缺失时的提示（临时停用 Gmail 后点"编辑邮件"）**

<img src="docs/screenshots/13-intent-missing.png" alt="应用缺失提示" height="600" />

---

## 五、界面与主题

两个页面都是自绘顶栏，主题固定浅色、去掉系统 ActionBar，这样顶栏的高度、颜色、标题字号都能自己定。

```xml
<!-- 固定浅色 + 无 ActionBar：顶栏都是自绘的，不再依赖系统标题栏 -->
<style name="Base.Theme.Experiment04" parent="Theme.Material3.Light.NoActionBar">
    <item name="colorPrimary">@color/brand</item>
    <item name="colorOnPrimary">@color/white</item>
    <item name="android:statusBarColor">@color/brand_dark</item>
    <item name="android:windowLightStatusBar">false</item>
    <item name="android:windowBackground">@color/bg_page</item>
    <item name="android:navigationBarColor">@color/bg_page</item>
</style>
```

配色（`colors.xml`），全部从讲义参考图上的青色取：

| 名称 | 值 | 用在哪 |
|---|---|---|
| `brand` | `#FF0E7B76` | 顶栏底色、主按钮、工具箱按钮 |
| `brand_dark` | `#FF0A5F5B` | 状态栏，比顶栏再深一档 |
| `bg_page` | `#FFF4F6F6` | 页面底色 |
| `bg_viewfinder` | `#FFE8EDEC` | 预览区空态那块灰底 |
| `text_main` | `#FF1F2A2A` | 正文 |
| `text_sub` | `#FF7A8A8A` | "暂无图片"、底部说明 |

工具箱那七个按钮如果每个都写一遍尺寸和配色，改一次要改七处，所以抽成一个 style：

```xml
<style name="ToolboxButton" parent="Widget.Material3.Button">
    <item name="android:layout_width">match_parent</item>
    <item name="android:layout_height">52dp</item>
    <item name="android:layout_marginBottom">12dp</item>
    <item name="android:insetTop">0dp</item>
    <item name="android:insetBottom">0dp</item>
    <item name="android:textColor">@color/white</item>
    <item name="android:textSize">15sp</item>
    <item name="backgroundTint">@color/brand</item>
    <item name="cornerRadius">12dp</item>
</style>
```

`insetTop` / `insetBottom` 这两行是为了让按钮的真实高度就是 52dp——Material 按钮默认会往里缩 6dp 留阴影空间，不归零的话七个按钮看起来高矮和间距都对不上。

---

## 六、怎么跑起来

1. 用 Android Studio 打开工程根目录（含 `settings.gradle.kts` 的那一层），等 Gradle 同步完。
2. SDK 路径写在工程根目录的 `local.properties` 里，换成自己机器上的路径即可，例如 `<你的 Android SDK 目录>`。
3. 编译工具链要求 JDK 25，直接用 Android Studio 自带的 JBR 最省事（`Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK` 里选 `jbr-25`）。选成 JDK 17 / 21 会触发 Gradle 去远程下载 toolchain，多数网络环境下这一步会失败。
4. 选一个 Android 13 及以上的设备或模拟器运行。低于 13 也能跑，照片选择器会自动换成旧版文件选择器。
5. 命令行构建：在工程根目录执行 `./gradlew assembleDebug`，产物在 `app/build/outputs/apk/debug/app-debug.apk`。命令行的话先把 `JAVA_HOME` 指向 JDK 25。

模拟器上建议先往相册放几张照片（把图片拖进模拟器窗口，或者 `adb push` 之后再触发一次媒体扫描），否则照片选择器里是空的，实验一没法演示。

---

## 七、目录结构

```
Experiment04/
├── app/src/main/
│   ├── java/com/example/experiment04/
│   │   ├── MainActivity.kt              # 实验一：图片选择与预览
│   │   └── IntentToolboxActivity.kt     # 实验二：七个隐式 Intent
│   ├── res/
│   │   ├── layout/activity_main.xml     # 主页面：顶栏 + 预览卡 + 主按钮
│   │   ├── layout/activity_intent_toolbox.xml  # 工具箱：返回 + 标题 + 七个按钮
│   │   └── values/{colors,strings,themes}.xml  # 配色、文案、主题与按钮样式
│   └── AndroidManifest.xml              # 无任何权限声明
├── docs/screenshots/                    # 13 张实机截图
└── README.md
```

---

## 八、截图索引

| 文件 | 内容 |
|---|---|
| `01-photo-empty.png` | 主页空态 |
| `02-photo-picker.png` | 系统照片选择器 |
| `03-photo-selected.png` | 选中后预览 |
| `04-photo-reselected.png` | 再次选择后预览更新 |
| `05-toolbox.png` | 工具箱页面 |
| `06-intent-web.png` | 打开网页 |
| `07-intent-dial.png` | 打开拨号界面 |
| `08-intent-sms.png` | 编辑短信 |
| `09-intent-map.png` | 打开地图（地名已传入，模拟器无外网） |
| `10-intent-mail.png` | 编辑邮件（Gmail 未登录，停在添加账号页） |
| `11-intent-share.png` | 分享文本 |
| `12-intent-settings.png` | 打开系统设置 |
| `13-intent-missing.png` | 目标应用缺失时的提示 |

---

## 九、实验小结

实验一的关键不在"显示一张图"，而在**怎么合法地拿到这张图**。用系统 Photo Picker，应用只碰得到用户点过的那一张，权限清单里干干净净；把它复制成私有文件，又避开了临时授权的时效问题。

实验二把七种隐式 Intent 走了一遍，最直接的体会是：Intent 只是一张"委托单"，具体谁来干活由系统决定，所以**必须假定没人接**。统一入口里的那个 try/catch，比七个按钮各自的参数更值得记住。
