package com.example.experiment04

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/**
 * 实验二：Intent 工具箱。
 *
 * 七个按钮全部是隐式 Intent——不指定包名和类名，只说明"要做什么"，
 * 由系统在已安装的应用里挑一个合适的来响应。
 */
class IntentToolboxActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_intent_toolbox)

        findViewById<TextView>(R.id.tv_back).setOnClickListener { finish() }

        findViewById<MaterialButton>(R.id.btn_web).setOnClickListener { openWeb() }
        findViewById<MaterialButton>(R.id.btn_dial).setOnClickListener { openDial() }
        findViewById<MaterialButton>(R.id.btn_sms).setOnClickListener { editSms() }
        findViewById<MaterialButton>(R.id.btn_map).setOnClickListener { openMap() }
        findViewById<MaterialButton>(R.id.btn_mail).setOnClickListener { editMail() }
        findViewById<MaterialButton>(R.id.btn_share).setOnClickListener { shareText() }
        findViewById<MaterialButton>(R.id.btn_settings).setOnClickListener { openSettings() }
    }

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
}
