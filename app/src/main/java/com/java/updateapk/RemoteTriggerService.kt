package com.java.updateapk

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.Inet4Address
import java.net.NetworkInterface

class RemoteTriggerService : Service() {

    companion object {
        const val PORTA_HTTP = 8765

        private val _gatilhoAtualizacao = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val gatilhoAtualizacao = _gatilhoAtualizacao.asSharedFlow()

        fun obterIpLocal(): String {
            try {
                val interfaces = NetworkInterface.getNetworkInterfaces()
                while (interfaces.hasMoreElements()) {
                    val intf = interfaces.nextElement()
                    val addrs = intf.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            return addr.hostAddress ?: "0.0.0.0"
                        }
                    }
                }
            } catch (_: Exception) {
            }
            return "0.0.0.0"
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null

    override fun onCreate() {
        super.onCreate()
        iniciarNotificacao()
        iniciarServidorHttp()
    }

    private fun iniciarNotificacao() {
        val channelId = "updateapk_remote_channel"
        val channel = NotificationChannel(
            channelId,
            "Gatilho Remoto UpdateApk",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("UpdateApk • Escuta Remota Ativa")
            .setContentText("Aguardando comando GET /atualizar na porta 8765")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(202, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(202, notification)
        }
    }

    private fun iniciarServidorHttp() {
        serviceScope.launch {
            try {
                serverSocket = ServerSocket(PORTA_HTTP)
                while (!serverSocket!!.isClosed) {
                    val client = serverSocket!!.accept()
                    launch {
                        try {
                            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                            val primeiraLinha = reader.readLine() ?: ""
                            val output = client.getOutputStream()

                            if (primeiraLinha.startsWith("GET /atualizar")) {
                                val intentUi = Intent(this@RemoteTriggerService, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                                startActivity(intentUi)
                                _gatilhoAtualizacao.tryEmit(Unit)

                                val httpResp = "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: text/plain; charset=UTF-8\r\n" +
                                        "Connection: close\r\n\r\n" +
                                        "Gatilho enviado para a tela do UpdateApk!"
                                output.write(httpResp.toByteArray(Charsets.UTF_8))
                            }
                            else {
                                val httpResp = "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: text/plain; charset=UTF-8\r\n" +
                                        "Connection: close\r\n\r\n" +
                                        "UpdateApk Online. Use GET /atualizar"
                                output.write(httpResp.toByteArray(Charsets.UTF_8))
                            }
                            output.flush()
                        } catch (_: Exception) {
                        } finally {
                            try { client.close() } catch (_: Exception) {}
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun executarAtualizacaoSalva(): String {
        val prefs = getSharedPreferences("update_apk_prefs", Context.MODE_PRIVATE)
        val nomeApp = prefs.getString("nome_app", "") ?: ""
        val urlOrigem = prefs.getString("url_origem", "") ?: ""
        val usuario = prefs.getString("usuario_smb", "") ?: ""
        val senha = prefs.getString("senha_smb", "") ?: ""
        val destino = prefs.getString("caminho_destino", "") ?: ""
        val salvarCopia = prefs.getBoolean("salvar_copia", false)

        if (nomeApp.isBlank() || urlOrigem.isBlank()) {
            return "ERRO: Configure o APK e a pasta SMB no app primeiro."
        }

        val urlCompleta = "${urlOrigem.trimEnd('/', '\\')}/$nomeApp"
        val caminhoCopia = if (salvarCopia && destino.isNotBlank()) {
            "${destino.trimEnd('/', '\\')}/$nomeApp"
        } else null

        val resultado = baixarApkViaSmb(
            context = applicationContext,
            smbUrlRaw = urlCompleta,
            usuario = usuario,
            senha = senha,
            caminhoCopia = caminhoCopia,
            onStatus = {},
            onProgresso = { _, _, _, _, _ -> }
        )

        return resultado.fold(
            onSuccess = { arquivoApk ->
                instalarApkInteligente(applicationContext, arquivoApk)
            },
            onFailure = { erro ->
                "ERRO SMB: ${erro.message}"
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        try { serverSocket?.close() } catch (_: Exception) {}
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
