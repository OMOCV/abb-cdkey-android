package com.abb.cdkey

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.*

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvFileInfo: TextView
    private lateinit var btnSelectFile: Button
    private lateinit var btnEncrypt: Button
    private lateinit var btnDecrypt: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var layoutResult: View

    private var selectedUri: Uri? = null
    private var selectedFileName: String = ""

    // 选文件
    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            selectedUri = it
            selectedFileName = getFileName(it)
            tvFileInfo.text = "已选择：$selectedFileName"
            btnEncrypt.isEnabled = true
            btnDecrypt.isEnabled = true
            updateStatus("就绪 — 请选择操作", false)
        }
    }

    // 保存加密结果
    private var pendingEncryptedData: ByteArray? = null
    private var pendingSaveMode: String = "encrypt"

    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        uri?.let { saveUri ->
            val data = pendingEncryptedData ?: return@let
            try {
                contentResolver.openOutputStream(saveUri)?.use { it.write(data) }
                val mode = if (pendingSaveMode == "encrypt") "加密" else "解密"
                updateStatus("✅ ${mode}完成！已保存到所选位置", false)
                showSuccessDialog(mode, getFileName(saveUri))
            } catch (e: Exception) {
                updateStatus("❌ 保存失败：${e.message}", true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tv_status)
        tvFileInfo = findViewById(R.id.tv_file_info)
        btnSelectFile = findViewById(R.id.btn_select_file)
        btnEncrypt = findViewById(R.id.btn_encrypt)
        btnDecrypt = findViewById(R.id.btn_decrypt)
        progressBar = findViewById(R.id.progress_bar)
        layoutResult = findViewById(R.id.layout_result)

        btnEncrypt.isEnabled = false
        btnDecrypt.isEnabled = false

        btnSelectFile.setOnClickListener {
            pickFile.launch("*/*")
        }

        btnEncrypt.setOnClickListener {
            processFile(encrypt = true)
        }

        btnDecrypt.setOnClickListener {
            processFile(encrypt = false)
        }
    }

    private fun processFile(encrypt: Boolean) {
        val uri = selectedUri ?: return
        updateStatus("处理中…", false)
        progressBar.visibility = View.VISIBLE
        btnEncrypt.isEnabled = false
        btnDecrypt.isEnabled = false

        Thread {
            try {
                val inputBytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IOException("无法读取文件")

                val resultBytes: ByteArray
                val outName: String

                if (encrypt) {
                    if (CryptEngine.isEncrypted(inputBytes)) {
                        runOnUiThread {
                            progressBar.visibility = View.GONE
                            btnEncrypt.isEnabled = true
                            btnDecrypt.isEnabled = true
                            updateStatus("⚠️ 该文件已经是加密状态，无需重复加密", true)
                        }
                        return@Thread
                    }
                    resultBytes = CryptEngine.encrypt(inputBytes, selectedFileName)
                    outName = selectedFileName + ".mod"
                } else {
                    resultBytes = CryptEngine.decrypt(inputBytes)
                    outName = selectedFileName
                        .removeSuffix(".mod")
                        .removeSuffix(".encrypted")
                        .let { if (it == selectedFileName) "decrypted_$selectedFileName" else it }
                }

                pendingEncryptedData = resultBytes
                pendingSaveMode = if (encrypt) "encrypt" else "decrypt"

                runOnUiThread {
                    progressBar.visibility = View.GONE
                    btnEncrypt.isEnabled = true
                    btnDecrypt.isEnabled = true
                    saveFile.launch(outName)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progressBar.visibility = View.GONE
                    btnEncrypt.isEnabled = true
                    btnDecrypt.isEnabled = true
                    updateStatus("❌ 错误：${e.message}", true)
                }
            }
        }.start()
    }

    private fun updateStatus(msg: String, isError: Boolean) {
        tvStatus.text = msg
        tvStatus.setTextColor(
            if (isError) getColor(android.R.color.holo_red_light)
            else getColor(android.R.color.holo_green_dark)
        )
    }

    private fun showSuccessDialog(mode: String, outName: String) {
        AlertDialog.Builder(this)
            .setTitle("${mode}成功")
            .setMessage("文件已保存：\n$outName")
            .setPositiveButton("确定", null)
            .show()
    }

    private fun getFileName(uri: Uri): String {
        var name = "unknown"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) name = cursor.getString(idx)
        }
        return name
    }
}
