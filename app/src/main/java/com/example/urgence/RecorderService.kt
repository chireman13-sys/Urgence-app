package com.example.urgence

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.location.LocationManager
import android.media.*
import android.os.*
import android.util.Log
import android.view.Surface
import androidx.core.app.NotificationCompat
import java.io.File

class RecorderService : Service() {

    private val TAG = "RecorderService"
    private var cameraManager: CameraManager? = null
    private var audioRecorder: MediaRecorder? = null
    private var backRecorder: MediaRecorder? = null
    private var frontRecorder: MediaRecorder? = null
    private var backCamera: CameraDevice? = null
    private var frontCamera: CameraDevice? = null
    private var backSession: CameraCaptureSession? = null
    private var frontSession: CameraCaptureSession? = null
    private var isRecording = false
    private var pendingPhotos = 0
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra("mode") ?: return START_STICKY
        if (mode == "stop") { stopAll(); return START_STICKY }
        if (isRecording) return START_STICKY

        acquireWakeLock()
        createChannel()
        startForeground(1, buildNotif(mode))
        saveGps()

        when (mode) {
            "audio" -> startAudio()
            "video" -> startDualVideo()
            "photo" -> startDualPhoto()
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun saveGps() {
        try {
            val lm = getSystemService(LOCATION_SERVICE) as LocationManager
            val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val f = File(getExternalFilesDir(null), "gps.txt")
            val line = "${System.currentTimeMillis()} | lat=${loc?.latitude ?: "?"} | lon=${loc?.longitude ?: "?"}\n"
            f.appendText(line)
        } catch (e: Exception) {
            Log.e(TAG, "GPS failed", e)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Urgence::Recorder")
        wakeLock?.acquire(10 * 60 * 1000L)
    }

    private fun dirVideos(): File = File(getExternalFilesDir(null), "videos").apply { mkdirs() }
    private fun dirAudios(): File = File(getExternalFilesDir(null), "audios").apply { mkdirs() }
    private fun dirPhotos(): File = File(getExternalFilesDir(null), "photos").apply { mkdirs() }

    private fun startAudio() {
        try {
            val f = File(dirAudios(), "audio_${System.currentTimeMillis()}.m4a")
            audioRecorder = MediaRecorder(this).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(f.absolutePath)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                prepare()
                start()
            }
            isRecording = true
            Log.d(TAG, "Audio recording started: ${f.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Audio recording failed", e)
            stopAll()
        }
    }

    private fun startDualVideo() {
        cameraManager = getSystemService(CameraManager::class.java)
        val mgr = cameraManager ?: return stopAll()
        val concurrent = mgr.concurrentCameraIds
        val pair = concurrent.firstOrNull { it.size >= 2 }
        if (pair == null) { startSingleVideo(mgr); return }
        val (backId, frontId) = pickBackFront(pair.toList())
        val ts = System.currentTimeMillis()
        try {
            backRecorder = buildVideoRecorder(File(dirVideos(), "video_back_$ts.mp4"))
            frontRecorder = buildVideoRecorder(File(dirVideos(), "video_front_$ts.mp4"))
            val backSurface = backRecorder!!.surface
            val frontSurface = frontRecorder!!.surface
            openCamera(mgr, backId) { camB ->
                backCamera = camB
                openCamera(mgr, frontId) { camF ->
                    frontCamera = camF
                    if (camB != null && camF != null) startSessions(camB, camF, backSurface, frontSurface)
                    else stopAll()
                }
            }
        } catch (e: Exception) { Log.e(TAG, "dual video failed", e); stopAll() }
    }

    private fun buildVideoRecorder(f: File) = MediaRecorder(this).apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setVideoSource(MediaRecorder.VideoSource.SURFACE)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setOutputFile(f.absolutePath)
        setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setVideoFrameRate(30)
        prepare()
    }

    private fun startSessions(camB: CameraDevice, camF: CameraDevice, surfB: Surface, surfF: Surface) {
        val reqB = camB.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply { addTarget(surfB) }
        val reqF = camF.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply { addTarget(surfF) }
        camB.createCaptureSession(listOf(surfB), object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(s: CameraCaptureSession) {
                backSession = s
                s.setRepeatingRequest(reqB.build(), null, null)
                try { backRecorder?.start(); frontRecorder?.start() } catch (e: Exception) { stopAll() }
                isRecording = true
            }
            override fun onConfigureFailed(s: CameraCaptureSession) { stopAll() }
        }, null)
        camF.createCaptureSession(listOf(surfF), object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(s: CameraCaptureSession) {
                frontSession = s
                s.setRepeatingRequest(reqF.build(), null, null)
            }
            override fun onConfigureFailed(s: CameraCaptureSession) { stopAll() }
        }, null)
    }

    private fun startDualPhoto() {
        cameraManager = getSystemService(CameraManager::class.java)
        val mgr = cameraManager ?: return stopAll()
        val concurrent = mgr.concurrentCameraIds
        val pair = concurrent.firstOrNull { it.size >= 2 }
        if (pair == null) { stopAll(); return }
        val (backId, frontId) = pickBackFront(pair.toList())
        pendingPhotos = 2
        val ts = System.currentTimeMillis()
        captureOne(mgr, backId, File(dirPhotos(), "photo_back_$ts.jpg"))
        captureOne(mgr, frontId, File(dirPhotos(), "photo_front_$ts.jpg"))
    }

    private fun captureOne(mgr: CameraManager, id: String, out: File) {
        openCamera(mgr, id) { cam ->
            if (cam == null) { photoDone(); return@openCamera }
            val reader = ImageReader.newInstance(1280, 720, ImageFormat.JPEG, 2)
            reader.setOnImageAvailableListener({ r ->
                val img = r.acquireLatestImage()
                if (img != null) {
                    val buf = img.planes[0].buffer
                    val bytes = ByteArray(buf.remaining())
                    buf.get(bytes)
                    img.close()
                    out.writeBytes(bytes)
                }
                r.close()
                cam.close()
                photoDone()
            }, null)

            val previewReq = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(reader.surface)
            }
            cam.createCaptureSession(listOf(reader.surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    s.setRepeatingRequest(previewReq.build(), null, null)
                    Handler(Looper.getMainLooper()).postDelayed({
                        try {
                            val capReq = cam.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                addTarget(reader.surface)
                            }
                            s.capture(capReq.build(), null, null)
                        } catch (e: Exception) { photoDone() }
                    }, 800)
                }
                override fun onConfigureFailed(s: CameraCaptureSession) { photoDone() }
            }, null)
        }
    }

    private fun photoDone() {
        pendingPhotos -= 1
        if (pendingPhotos <= 0) stopAll()
    }

    private fun startSingleVideo(mgr: CameraManager) {
        val id = mgr.cameraIdList.firstOrNull() ?: return stopAll()
        val rec = MediaRecorder(this).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(File(dirVideos(), "video_${System.currentTimeMillis()}.mp4").absolutePath)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            prepare()
        }
        openCamera(mgr, id) { cam ->
            if (cam == null) { stopAll(); return@openCamera }
            val surf = rec.surface
            val req = cam.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply { addTarget(surf) }
            cam.createCaptureSession(listOf(surf), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    s.setRepeatingRequest(req.build(), null, null)
                    rec.start()
                    isRecording = true
                }
                override fun onConfigureFailed(s: CameraCaptureSession) { stopAll() }
            }, null)
        }
    }

    private fun openCamera(mgr: CameraManager, id: String, cb: (CameraDevice?) -> Unit) {
        try {
            mgr.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(cam: CameraDevice) = cb(cam)
                override fun onDisconnected(cam: CameraDevice) = cb(null)
                override fun onError(cam: CameraDevice, e: Int) = cb(null)
            }, null)
        } catch (e: Exception) { cb(null) }
    }

    private fun isFront(id: String): Boolean = cameraManager?.getCameraCharacteristics(id)?.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT

    private fun pickBackFront(ids: List<String>): Pair<String, String> {
        val front = ids.firstOrNull { isFront(it) } ?: ids[0]
        val back = ids.firstOrNull { !isFront(it) } ?: ids.getOrElse(1) { ids[0] }
        return back to front
    }

    private fun stopAll() {
        try { backSession?.close() } catch (_: Exception) {}
        try { frontSession?.close() } catch (_: Exception) {}
        try { backRecorder?.stop(); backRecorder?.release() } catch (_: Exception) {}
        try { frontRecorder?.stop(); frontRecorder?.release() } catch (_: Exception) {}
        try { audioRecorder?.stop(); audioRecorder?.release() } catch (_: Exception) {}
        try { backCamera?.close() } catch (_: Exception) {}
        try { frontCamera?.close() } catch (_: Exception) {}
        backRecorder = null
        frontRecorder = null
        audioRecorder = null
        backSession = null
        frontSession = null
        backCamera = null
        frontCamera = null
        isRecording = false
        wakeLock?.release()
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { super.onDestroy(); stopAll() }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel("urg", "Urgence", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotif(m: String): Notification =
        NotificationCompat.Builder(this, "urg")
            .setContentTitle("Urgence")
            .setContentText("Enregistrement $m en cours")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
}
