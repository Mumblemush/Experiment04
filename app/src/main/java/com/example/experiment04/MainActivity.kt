package com.example.experiment04

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.io.File

/**
 * 实验一：用系统 Photo Picker 选一张图片并预览。
 *
 * 选择器只把"这张图的 Uri"交回来，读取权限是临时授予的，
 * 所以这里顺手复制一份到应用私有目录，重启后也能接着显示。
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREFS = "photo_prefs"
        private const val KEY_PATH = "last_path"
        private const val MAX_SIDE = 1080          // 预览解码的最长边
    }

    private lateinit var ivPreview: ImageView
    private lateinit var tvEmpty: TextView
    private lateinit var btnPick: MaterialButton

    // 系统照片选择器：Android 13+ 走原生 Photo Picker，低版本自动回落到文件选择器
    private val pickImage = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) showPicked(uri)           // 点了取消时 uri 为 null，什么都不做
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        ivPreview = findViewById(R.id.iv_preview)
        tvEmpty = findViewById(R.id.tv_empty)
        btnPick = findViewById(R.id.btn_pick)

        btnPick.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        findViewById<TextView>(R.id.btn_toolbox).setOnClickListener {
            startActivity(Intent(this, IntentToolboxActivity::class.java))
        }

        restoreLast()
    }

    /** 上次选过的图还在私有目录里，就直接铺回去 */
    private fun restoreLast() {
        val path = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_PATH, null) ?: return
        val file = File(path)
        if (file.exists()) showLocal(file)
    }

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
        if (copied == null || copied.length() == 0L) {
            Toast.makeText(this, R.string.pick_failed, Toast.LENGTH_SHORT).show()
            return
        }
        getSharedPreferences(PREFS, MODE_PRIVATE)
            .edit().putString(KEY_PATH, copied.absolutePath).apply()
        showLocal(copied)
    }

    private fun showLocal(file: File) {
        val bitmap = decodeSampled(file, MAX_SIDE)
        if (bitmap == null) {
            Toast.makeText(this, R.string.pick_failed, Toast.LENGTH_SHORT).show()
            return
        }
        ivPreview.setImageBitmap(bitmap)
        ivPreview.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        btnPick.setText(R.string.repick_image)
    }

    /**
     * 两遍解码：第一遍只读尺寸（不占像素内存），算出 2 的幂次采样率，
     * 第二遍才按采样率真正解码，避免几千万像素的照片直接把内存撑爆。
     */
    private fun decodeSampled(file: File, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }
}
