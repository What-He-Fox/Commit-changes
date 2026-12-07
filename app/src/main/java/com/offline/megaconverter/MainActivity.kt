package com.offline.megaconverter

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private val selectedUris = mutableListOf<Uri>()
    private lateinit var statusText: TextView
    private lateinit var formatInput: EditText
    private lateinit var convertBtn: Button
    private lateinit var selectBtn: Button

    private val presetFormats = arrayOf(
        "jpg", "png", "webp", "bmp", "tiff", "ico",
        "mp4", "mkv", "avi", "mov", "webm", "gif", "flv", "ts",
        "mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma"
    )

    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selectedUris.clear()
            val data = result.data
            if (data?.clipData != null) {
                val count = data.clipData!!.itemCount
                for (i in 0 until count) {
                    selectedUris.add(data.clipData!!.getItemAt(i).uri)
                }
            } else if (data?.data != null) {
                selectedUris.add(data.data!!)
            }
            statusText.text = "${selectedUris.size} adet dosya seçildi. Hedef formatı seçip dönüştürün."
            convertBtn.isEnabled = selectedUris.isNotEmpty()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        selectBtn = Button(this).apply {
            text = "1. Dosyaları Seç (Sınırsız / Çoklu / CR2 dahil)"
        }

        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, presetFormats)
        }

        formatInput = EditText(this).apply {
            hint = "Veya özel uzantı yazın (örn: dng, tga, ac3, 3gp)"
        }

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, pos: Int, id: Long) {
                formatInput.setText(presetFormats[pos])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        convertBtn = Button(this).apply {
            text = "2. Tümünü Dönüştür (Download/MegaConverter)"
            isEnabled = false
        }

        statusText = TextView(this).apply {
            text = "Hazır. Yüzlerce dosyayı aynı anda seçebilirsiniz."
            setPadding(0, 32, 0, 0)
            textSize = 15f
        }

        layout.addView(selectBtn)
        layout.addView(TextView(this).apply { text = "\nHazır Format Seçin:"; textSize = 14f })
        layout.addView(spinner)
        layout.addView(formatInput)
        layout.addView(convertBtn)
        layout.addView(statusText)

        setContentView(layout)

        selectBtn.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            filePicker.launch(intent)
        }

        convertBtn.setOnClickListener {
            val targetExt = formatInput.text.toString().trim().lowercase().removePrefix(".")
            if (targetExt.isEmpty()) {
                Toast.makeText(this, "Lütfen bir hedef uzantı girin", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startBatchConversion(targetExt)
        }
    }

    private fun startBatchConversion(targetExt: String) {
        selectBtn.isEnabled = false
        convertBtn.isEnabled = false

        Thread {
            val outDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MegaConverter")
            if (!outDir.exists()) outDir.mkdirs()

            var successCount = 0
            val total = selectedUris.size

            selectedUris.forEachIndexed { index, uri ->
                val originalName = getFileName(uri)
                val baseName = originalName.substringBeforeLast(".")
                runOnUiThread {
                    statusText.text = "Dönüştürülüyor (${index + 1} / $total):\n$originalName -> .$targetExt"
                }

                val tempInput = File(cacheDir, "temp_${System.currentTimeMillis()}_$originalName")
                try {
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempInput).use { output -> input.copyTo(output) }
                    }

                    val outFile = File(outDir, "${baseName}_${System.currentTimeMillis()}.$targetExt")
                    val cmd = "-y -i \"${tempInput.absolutePath}\" -q:v 2 \"${outFile.absolutePath}\""
                    val session = FFmpegKit.execute(cmd)

                    if (ReturnCode.isSuccess(session.returnCode)) {
                        successCount++
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    if (tempInput.exists()) tempInput.delete()
                }
            }

            runOnUiThread {
                statusText.text = "Tamamlandı! $total dosyadan $successCount tanesi dönüştürüldü.\nKonum: İndirilenler / MegaConverter"
                selectBtn.isEnabled = true
                convertBtn.isEnabled = true
            }
        }.start()
    }

    private fun getFileName(uri: Uri): String {
        var name = "dosya_${System.currentTimeMillis()}"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1) name = cursor.getString(idx)
            }
        }
        return name
    }
}
