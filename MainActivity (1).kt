package com.example.jarvis

import android.Manifest
import android.app.Activity
import android.app.SearchManager
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val tr = Locale("tr", "TR")
    private lateinit var tts: TextToSpeech
    private lateinit var ekran: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ekran = TextView(this).apply {
            textSize = 20f
            gravity = Gravity.CENTER
            text = "Butona basıp konuş"
        }
        val buton = Button(this).apply {
            text = "🎤 Dinle"
            setOnClickListener { dinle() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            addView(ekran)
            addView(buton)
        })
        tts = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) tts.language = tr }
        requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 1)
    }

    private fun dinle() {
        tts.stop()
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
        try { startActivityForResult(i, 2) }
        catch (e: Exception) { soyle("Ses tanıma bulunamadı") }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 2 || resultCode != RESULT_OK) return
        val soz = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        try { calistir(soz.lowercase(tr).trim()) }
        catch (e: Exception) { soyle("Bunu yapamadım") }
    }

    private fun soyle(metin: String) {
        ekran.text = metin
        tts.speak(metin, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun calistir(k: String) {
        val sayilar = Regex("\\d+").findAll(k).map { it.value.toInt() }.toList()
        when {
            "alarm" in k -> {
                val saat = sayilar.getOrNull(0) ?: return soyle("Saati de söyle")
                val dakika = sayilar.getOrNull(1) ?: 0
                startActivity(Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, saat)
                    .putExtra(AlarmClock.EXTRA_MINUTES, dakika))
                soyle("Alarm ayarlanıyor")
            }
            "zamanlayıcı" in k || "sayaç" in k -> {
                val sure = sayilar.firstOrNull() ?: return soyle("Süreyi de söyle")
                val carpan = if ("saniye" in k) 1 else 60
                startActivity(Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, sure * carpan))
                soyle("Zamanlayıcı başlatılıyor")
            }
            "saat kaç" in k -> soyle("Saat " + SimpleDateFormat("HH:mm", tr).format(Date()))
            "tarih" in k || "günlerden" in k ->
                soyle(SimpleDateFormat("d MMMM yyyy, EEEE", tr).format(Date()))
            "fener" in k -> fener("kapat" !in k)
            k.startsWith("internette ") -> {
                val aranan = k.removePrefix("internette ").removeSuffix(" ara")
                startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, aranan))
            }
            k.startsWith("yol tarifi ") ->
                git("geo:0,0?q=" + Uri.encode(k.removePrefix("yol tarifi ")))
            k.endsWith(" ara") -> ara(ekiSil(k.removeSuffix(" ara")))
            k.endsWith(" aç") -> uygulamaAc(ekiSil(k.removeSuffix(" aç")))
            else -> soyle("Anlamadım: $k")
        }
    }

    // "Ahmet'i" -> "Ahmet"
    private fun ekiSil(s: String) = s.substringBefore("'").substringBefore("’").trim()

    private fun git(adres: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(adres)))

    private fun fener(acik: Boolean) {
        val kamera = getSystemService(CAMERA_SERVICE) as CameraManager
        val id = kamera.cameraIdList.first {
            kamera.getCameraCharacteristics(it)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        kamera.setTorchMode(id, acik)
        soyle(if (acik) "Fener açıldı" else "Fener kapandı")
    }

    // Numarayı çevirme ekranına yazar, aramayı sen başlatırsın
    private fun ara(kim: String) {
        var numara: String? = null
        if (kim.any { it.isDigit() }) numara = kim
        else if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            val uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(kim))
            contentResolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)?.use {
                if (it.moveToFirst()) numara = it.getString(0)
            }
        }
        val bulunan = numara ?: return soyle("$kim rehberde bulunamadı")
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(bulunan))))
        soyle("$kim aranmak üzere hazır")
    }

    private fun uygulamaAc(ad: String) {
        val sorgu = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val liste = packageManager.queryIntentActivities(sorgu, 0)
            .map { it.loadLabel(packageManager).toString().lowercase(tr) to it.activityInfo.packageName }
        val uygulama = liste.firstOrNull { it.first == ad }
            ?: liste.firstOrNull { ad.isNotEmpty() && ad in it.first }
            ?: return soyle("$ad bulunamadı")
        startActivity(packageManager.getLaunchIntentForPackage(uygulama.second))
        soyle("$ad açılıyor")
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
