package com.java.updateapk

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.java.updateapk.ui.theme.UpdateApkTheme
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Properties
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import androidx.compose.foundation.background
import android.widget.Toast
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.ImageBitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.rememberUpdatedState

@Composable
fun carregarIconeMipmap(idRecurso: Int, tamanhoDp: Int = 30): ImageBitmap {
    val context = LocalContext.current
    return remember(idRecurso, tamanhoDp) {
        val sizePx = (tamanhoDp * context.resources.displayMetrics.density).toInt()
        val drawable = ContextCompat.getDrawable(context, idRecurso)
            ?: throw IllegalStateException("Drawable não encontrado: $idRecurso")

        val bitmap = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)

        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)

        bitmap.asImageBitmap()
    }
}

data class PerfilApk(
    val nomeApk: String,
    val pastaOrigem: String,
    val pastaDestino: String
)

private fun carregarHistoricoPerfis(prefs: android.content.SharedPreferences): List<PerfilApk> {
    val jsonStr = prefs.getString("historico_perfis", "[]") ?: "[]"
    return try {
        val array = JSONArray(jsonStr)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            PerfilApk(
                nomeApk = obj.optString("nomeApk", ""),
                pastaOrigem = obj.optString("pastaOrigem", ""),
                pastaDestino = obj.optString("pastaDestino", "")
            )
        }.filter { it.nomeApk.isNotBlank() }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun salvarHistoricoPerfis(prefs: android.content.SharedPreferences, lista: List<PerfilApk>) {
    val array = JSONArray()
    lista.take(10).forEach { perfil ->
        val obj = JSONObject().apply {
            put("nomeApk", perfil.nomeApk)
            put("pastaOrigem", perfil.pastaOrigem)
            put("pastaDestino", perfil.pastaDestino)
        }
        array.put(obj)
    }
    prefs.edit().putString("historico_perfis", array.toString()).apply()
}

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var telaSobreAberta by remember { mutableStateOf(false) }
            var menuAberto by remember { mutableStateOf(false) }

            BackHandler(enabled = telaSobreAberta) {
                telaSobreAberta = false
            }

            UpdateApkTheme(darkTheme = true, dynamicColor = false) {
                Scaffold(
                    containerColor = Color(0xFF121417),
                    topBar = {
                        // ✅ CORREÇÃO: Estado inicial falso para evitar crash na composição
                        var shizukuAtivo by remember { mutableStateOf(false) }

                        // ✅ CORREÇÃO: Verificação segura após a UI ser montada
                        LaunchedEffect(Unit) {
                            try {
                                if (Shizuku.pingBinder()) {
                                    shizukuAtivo = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                                } else {
                                    shizukuAtivo = false
                                }
                            } catch (_: Throwable) {
                                shizukuAtivo = false
                            }
                        }

                        DisposableEffect(Unit) {
                            val binderReceived = Shizuku.OnBinderReceivedListener {
                                try {
                                    shizukuAtivo = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                                } catch (_: Throwable) {
                                    shizukuAtivo = false
                                }
                            }
                            val binderDead = Shizuku.OnBinderDeadListener {
                                shizukuAtivo = false
                            }
                            val permResult = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
                                shizukuAtivo = grantResult == PackageManager.PERMISSION_GRANTED
                            }

                            // Adiciona listeners apenas se necessário, protegido
                            try {
                                Shizuku.addBinderReceivedListenerSticky(binderReceived)
                                Shizuku.addBinderDeadListener(binderDead)
                                Shizuku.addRequestPermissionResultListener(permResult)
                            } catch (_: Throwable) {}

                            onDispose {
                                try {
                                    Shizuku.removeBinderReceivedListener(binderReceived)
                                    Shizuku.removeBinderDeadListener(binderDead)
                                    Shizuku.removeRequestPermissionResultListener(permResult)
                                } catch (_: Throwable) {}
                            }
                        }

                        TopAppBar(
                            navigationIcon = {
                                if (telaSobreAberta) {
                                    IconButton(onClick = { telaSobreAberta = false }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Voltar"
                                        )
                                    }
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // ✅ Carrega o mipmap como bitmap rasterizado
                                    Image(
                                        bitmap = carregarIconeMipmap(R.mipmap.ic_launcher_round, 30),
                                        contentDescription = "Ícone UpdateApk",
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                    )
                                    Text(
                                        text = buildAnnotatedString {
                                            withStyle(
                                                style = SpanStyle(
                                                    fontSize = 19.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            ) {
                                                append("UpdateApk")
                                            }
                                            if (telaSobreAberta) {
                                                withStyle(
                                                    style = SpanStyle(
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = Color(0xFF94A3B8)
                                                    )
                                                ) {
                                                    append(" • Sobre")
                                                }
                                            }
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                val contextBar = LocalContext.current
                                Surface(
                                    onClick = {
                                        try {
                                            if (Shizuku.pingBinder()) {
                                                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                                                    Shizuku.requestPermission(1001)
                                                } else {
                                                    Toast.makeText(contextBar, "Shizuku já está ativo!", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                Toast.makeText(contextBar, "Inicie o Shizuku primeiro.", Toast.LENGTH_SHORT).show()
                                            }
                                        } catch (_: Throwable) {
                                            Toast.makeText(contextBar, "Erro ao acessar Shizuku.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = if (shizukuAtivo) Color(0xFF064E3B) else Color(0xFF272C33),
                                    border = BorderStroke(
                                        1.dp,
                                        if (shizukuAtivo) Color(0xFF10B981) else Color(0xFF3F4752)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(
                                                    color = if (shizukuAtivo) Color(0xFF34D399) else Color(0xFF94A3B8),
                                                    shape = RoundedCornerShape(50)
                                                )
                                        )
                                        Text(
                                            text = if (shizukuAtivo) "Shizuku" else "Normal",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (shizukuAtivo) Color(0xFFA7F3D0) else Color(0xFFCBD5E1)
                                        )
                                    }
                                }

                                Box {
                                    IconButton(onClick = { menuAberto = true }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "Menu",
                                            tint = Color(0xFFE2E8F0)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuAberto,
                                        onDismissRequest = { menuAberto = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Atualizador") },
                                            leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                                            onClick = {
                                                menuAberto = false
                                                telaSobreAberta = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Sobre") },
                                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                            onClick = {
                                                menuAberto = false
                                                telaSobreAberta = true
                                            }
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color(0xFF1B1F24),
                                titleContentColor = Color(0xFFE2E8F0)
                            )
                        )
                    }
                ) { innerPadding ->
                    if (telaSobreAberta) {
                        TelaSobreUpdateApk(
                            modifier = Modifier.padding(innerPadding),
                            onVoltar = { telaSobreAberta = false }
                        )
                    } else {
                        TelaAtualizador(modifier = Modifier.padding(innerPadding))
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaAtualizador(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("update_apk_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var historicoPerfis by remember { mutableStateOf(carregarHistoricoPerfis(prefs)) }
    var menuHistoricoAberto by remember { mutableStateOf(false) }

    var nomeApp by remember {
        mutableStateOf(prefs.getString("nome_app", "Xplates-debug.apk") ?: "Xplates-debug.apk")
    }
    var urlOrigem by remember {
        mutableStateOf(
            prefs.getString("url_origem", "smb://192.168.0.13/rascunho")
                ?: "smb://192.168.0.13/rascunho"
        )
    }
    var usuarioSmb by remember { mutableStateOf(prefs.getString("usuario_smb", "") ?: "") }
    var senhaSmb by remember { mutableStateOf(prefs.getString("senha_smb", "") ?: "") }
    var caminhoDestino by remember {
        mutableStateOf(
            prefs.getString("caminho_destino", "/storage/emulated/0/Download")
                ?: "/storage/emulated/0/Download"
        )
    }
    var salvarCopiaDestino by remember { mutableStateOf(prefs.getBoolean("salvar_copia", false)) }

    var escutaRemotaAtiva by remember {
        mutableStateOf(prefs.getBoolean("escuta_remota_ativa", false))
    }
    var ipLocalDispositivo by remember {
        mutableStateOf(RemoteTriggerService.obterIpLocal())
    }

    LaunchedEffect(escutaRemotaAtiva) {
        val serviceIntent = Intent(context, RemoteTriggerService::class.java)
        if (escutaRemotaAtiva) {
            ipLocalDispositivo = RemoteTriggerService.obterIpLocal()
            ContextCompat.startForegroundService(context, serviceIntent)
        } else {
            context.stopService(serviceIntent)
        }
    }

    var baixando by remember { mutableStateOf(false) }
    var progresso by remember { mutableFloatStateOf(0f) }
    var statusTexto by remember { mutableStateOf("Pronto para atualizar direto da rede.") }
    var isErro by remember { mutableStateOf(false) }

    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(baixando) {
        view.keepScreenOn = baixando
        onDispose { view.keepScreenOn = false }
    }

    val nomeArquivoFinal = remember(nomeApp) {
        val limpo = nomeApp.trim()
        if (limpo.isEmpty()) ""
        else if (limpo.endsWith(".apk", ignoreCase = true)) limpo
        else "$limpo.apk"
    }

    val urlCompletaOrigem = remember(urlOrigem, nomeArquivoFinal) {
        val base = urlOrigem.trim().trimEnd('/', '\\')
        if (nomeArquivoFinal.isEmpty()) base else "$base/$nomeArquivoFinal"
    }

    val caminhoCompletoDestino = remember(caminhoDestino, nomeArquivoFinal) {
        val base = caminhoDestino.trim().trimEnd('/', '\\')
        if (nomeArquivoFinal.isEmpty()) base else "$base/$nomeArquivoFinal"
    }

    fun salvarPreferenciasEHistorico() {
        val origemLimpa = urlOrigem.trim().trimEnd('/', '\\')
        val destinoLimpo = caminhoDestino.trim().trimEnd('/', '\\')

        prefs.edit()
            .putString("nome_app", nomeArquivoFinal)
            .putString("url_origem", origemLimpa)
            .putString("usuario_smb", usuarioSmb.trim())
            .putString("senha_smb", senhaSmb)
            .putString("caminho_destino", destinoLimpo)
            .putBoolean("salvar_copia", salvarCopiaDestino)
            .apply()

        if (nomeArquivoFinal.isNotEmpty() && origemLimpa.isNotEmpty()) {
            val novoPerfil = PerfilApk(nomeArquivoFinal, origemLimpa, destinoLimpo)
            val atualizada = listOf(novoPerfil) + historicoPerfis.filterNot {
                it.nomeApk.equals(novoPerfil.nomeApk, ignoreCase = true) &&
                        it.pastaOrigem.equals(novoPerfil.pastaOrigem, ignoreCase = true)
            }
            historicoPerfis = atualizada.take(10)
            salvarHistoricoPerfis(prefs, historicoPerfis)
        }
    }

    fun iniciarAtualizacao() {
        if (baixando || urlOrigem.isBlank() || nomeArquivoFinal.isEmpty()) return
        salvarPreferenciasEHistorico()
        if (!context.packageManager.canRequestPackageInstalls()) {
            statusTexto = "Conceda permissão para instalar apps desconhecidos e tente novamente."
            isErro = true
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            )
            return
        }
        baixando = true
        progresso = 0f
        isErro = false
        statusTexto = "Conectando ao servidor..."

        downloadJob = scope.launch {
            val resultado = baixarApkViaSmb(
                context = context,
                smbUrlRaw = urlCompletaOrigem,
                usuario = usuarioSmb.trim(),
                senha = senhaSmb,
                caminhoCopia = if (salvarCopiaDestino) caminhoCompletoDestino else null,
                onStatus = { msg -> statusTexto = msg },
                onProgresso = { pct, mbLidos, mbTotal, segDec, segRest ->
                    progresso = pct
                    val decFmt = formatarTempo(segDec)
                    val restFmt = if (segRest >= 0) formatarTempo(segRest) else "--:--"
                    statusTexto = if (mbTotal > 0) {
                        "Copiando $nomeArquivoFinal: %.1f MB / %.1f MB\nDecorrido: %s  •  Restante: %s"
                            .format(mbLidos, mbTotal, decFmt, restFmt)
                    } else {
                        "Copiando $nomeArquivoFinal: %.1f MB\nDecorrido: %s"
                            .format(mbLidos, decFmt)
                    }
                }
            )
            baixando = false
            downloadJob = null
            resultado.onSuccess { arquivoApk ->
                statusTexto = "Instalando pacote..."
                isErro = false
                val msgInstalacao = instalarApkInteligente(context, arquivoApk)
                statusTexto = msgInstalacao
                isErro = msgInstalacao.startsWith("Falha")
            }.onFailure { erro ->
                if (erro is kotlinx.coroutines.CancellationException) {
                    statusTexto = "Transferência cancelada pelo usuário."
                    isErro = false
                } else {
                    statusTexto = "Erro SMB: ${erro.message}"
                    isErro = true
                }
            }
        }
    }
    val iniciarAtualizacaoAtual by rememberUpdatedState { iniciarAtualizacao() }

    LaunchedEffect(Unit) {
        RemoteTriggerService.gatilhoAtualizacao.collect {
            iniciarAtualizacaoAtual()   // ← agora usa sempre a versão atual
        }
    }

    val cardBg = Color(0xFF1B1F24)
    val cardBorder = BorderStroke(1.dp, Color(0xFF2D333B))
    val accentBlue = Color(0xFF2563EB)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Histórico Rápido (Dropdown)
        if (historicoPerfis.isNotEmpty()) {
            ExposedDropdownMenuBox(
                expanded = menuHistoricoAberto,
                onExpandedChange = { if (!baixando) menuHistoricoAberto = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = nomeArquivoFinal.ifEmpty { "Selecionar recente..." },
                    onValueChange = {},
                    readOnly = true,
                    enabled = !baixando,
                    singleLine = true,
                    label = { Text("Histórico Rápido") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuHistoricoAberto) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = menuHistoricoAberto,
                    onDismissRequest = { menuHistoricoAberto = false }
                ) {
                    historicoPerfis.forEach { perfil ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(perfil.nomeApk, fontWeight = FontWeight.Bold)
                                    Text(perfil.pastaOrigem, fontSize = 12.sp, color = Color(0xFF94A3B8))
                                }
                            },
                            trailingIcon = {
                                IconButton(onClick = {
                                    historicoPerfis = historicoPerfis.filterNot { it == perfil }
                                    salvarHistoricoPerfis(prefs, historicoPerfis)
                                }) {
                                    Text("✕", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                                }
                            },
                            onClick = {
                                nomeApp = perfil.nomeApk
                                urlOrigem = perfil.pastaOrigem
                                if (perfil.pastaDestino.isNotBlank()) caminhoDestino = perfil.pastaDestino
                                menuHistoricoAberto = false
                            }
                        )
                    }
                }
            }
        }

        // Card Principal
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = cardBorder
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Configuração do Pacote",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF60A5FA)
                )

                OutlinedTextField(
                    value = nomeApp,
                    onValueChange = { nomeApp = it },
                    label = { Text("Arquivo APK") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = urlOrigem,
                    onValueChange = { urlOrigem = it },
                    label = { Text("Pasta de Origem (SMB)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (nomeArquivoFinal.isNotEmpty()) {
                    Text(
                        text = urlCompletaOrigem,
                        fontSize = 12.sp,
                        color = Color(0xFF93C5FD)
                    )
                }

                // Rótulos curtos ("Usuário" e "Senha") para manter exatamente a mesma altura
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = usuarioSmb,
                        onValueChange = { usuarioSmb = it },
                        label = { Text("Usuário") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = senhaSmb,
                        onValueChange = { senhaSmb = it },
                        label = { Text("Senha") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = Color(0xFF2D333B))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Salvar cópia no destino", fontWeight = FontWeight.Medium, color = Color(0xFFE2E8F0))
                        Text(
                            "Desativado: instala direto do cache",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Switch(
                        checked = salvarCopiaDestino,
                        onCheckedChange = { salvarCopiaDestino = it }
                    )
                }

                if (salvarCopiaDestino) {
                    OutlinedTextField(
                        value = caminhoDestino,
                        onValueChange = { caminhoDestino = it },
                        label = { Text("Pasta de Destino") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(color = Color(0xFF2D333B))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Escuta Remota HTTP", fontWeight = FontWeight.Medium, color = Color(0xFFE2E8F0))
                        Text(
                            "Permite disparar atualização pelo PC (porta ${RemoteTriggerService.PORTA_HTTP})",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Switch(
                        checked = escutaRemotaAtiva,
                        onCheckedChange = { ativo ->
                            escutaRemotaAtiva = ativo
                            prefs.edit().putBoolean("escuta_remota_ativa", ativo).apply()
                            if (ativo) salvarPreferenciasEHistorico()
                        }
                    )
                }

                if (escutaRemotaAtiva) {
                    val comandoCurl = "curl http://$ipLocalDispositivo:${RemoteTriggerService.PORTA_HTTP}/atualizar"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF121417),
                        border = BorderStroke(1.dp, Color(0xFF2D333B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Comando UpdateApk", comandoCurl))
                                Toast.makeText(context, "Comando copiado!", Toast.LENGTH_SHORT).show()
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = comandoCurl,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF93C5FD)
                            )
                            Text(
                                text = "Toque para copiar o comando para o seu script .bat",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }

            }
        }
        if (!baixando) {
            Button(
                onClick = { iniciarAtualizacao() },
                enabled = urlOrigem.isNotBlank() && nomeArquivoFinal.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentBlue,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Atualizar $nomeArquivoFinal",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            OutlinedButton(
                onClick = {
                    downloadJob?.cancel()
                    downloadJob = null
                    baixando = false
                    progresso = 0f
                    statusTexto = "Transferência cancelada pelo usuário."
                    isErro = false
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, Color(0xFFF87171)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0xFF3B1219),
                    contentColor = Color(0xFFFCA5A5)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Cancelar Transferência",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (baixando) {
            LinearProgressIndicator(
                progress = { if (progresso > 0f) progresso else 0f },
                color = accentBlue,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isErro) Color(0xFF3B1219) else cardBg
            ),
            border = BorderStroke(1.dp, if (isErro) Color(0xFF7F1D1D) else Color(0xFF2D333B))
        ) {
            Text(
                text = statusTexto,
                modifier = Modifier.padding(14.dp),
                color = if (isErro) Color(0xFFFCA5A5) else Color(0xFFCBD5E1),
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun TelaSobreUpdateApk(
    modifier: Modifier = Modifier,
    onVoltar: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Image(
            bitmap = carregarIconeMipmap(R.mipmap.ic_launcher_round, 84),
            contentDescription = "Logo UpdateApk",
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
        )

        Text(
            text = "UpdateApk",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFE2E8F0)
        )

        Text(
            text = "Versão 1.0.0",
            fontSize = 14.sp,
            color = Color(0xFF94A3B8)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1F24)),
            border = BorderStroke(1.dp, Color(0xFF2D333B))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Sobre o Aplicativo",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF60A5FA)
                )
                Text(
                    text = "Utilitário Android para instalação e atualização rápida de pacotes .apk diretamente de pastas compartilhadas na rede local Windows (SMB2/SMB3), com suporte a instalação silenciosa via Shizuku e disparo remoto via HTTP.",
                    fontSize = 14.sp,
                    color = Color(0xFFCBD5E1),
                    lineHeight = 20.sp
                )

                HorizontalDivider(color = Color(0xFF2D333B))

                Text(
                    text = "Recursos Principais",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE2E8F0)
                )
                Text(
                    text = "• Cópia direta SMB2/SMB3 (jCIFS-NG)\n" +
                            "• Verificação inteligente de arquivo idêntico\n" +
                            "• Instalação sem cliques via Shizuku API\n" +
                            "• Gatilho remoto HTTP para integração com scripts .bat",
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                    lineHeight = 20.sp
                )
            }
        }

        OutlinedButton(
            onClick = onVoltar,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Voltar ao Atualizador", fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatarTempo(segundos: Long): String {
    val min = segundos / 60
    val seg = segundos % 60
    return "%02d:%02d".format(min, seg)
}

internal suspend fun baixarApkViaSmb(
    context: Context,
    smbUrlRaw: String,
    usuario: String,
    senha: String,
    caminhoCopia: String?,
    onStatus: (String) -> Unit,
    onProgresso: (Float, Float, Float, Long, Long) -> Unit
): Result<File> = withContext(Dispatchers.IO) {
    val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "UpdateApk::SmbCopyWakeLock").apply {
        acquire(10 * 60 * 1000L)
    }

    val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val wifiLockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        WifiManager.WIFI_MODE_FULL_LOW_LATENCY
    } else {
        @Suppress("DEPRECATION")
        WifiManager.WIFI_MODE_FULL_HIGH_PERF
    }
    val wifiLock = wifiManager.createWifiLock(wifiLockMode, "UpdateApk::SmbWifiLock").apply {
        acquire()
    }

    try {
        val barraInv = '\\'
        val urlNormalizada = when {
            smbUrlRaw.startsWith("smb://", ignoreCase = true) -> smbUrlRaw
            smbUrlRaw.startsWith("//") -> "smb:$smbUrlRaw"
            smbUrlRaw.startsWith(barraInv) -> "smb:" + smbUrlRaw.replace(barraInv, '/')
            else -> "smb://$smbUrlRaw"
        }

        val props = Properties().apply {
            setProperty("jcifs.smb.client.minVersion", "SMB202")
            setProperty("jcifs.smb.client.maxVersion", "SMB311")
            setProperty("jcifs.smb.client.responseTimeout", "60000")
            setProperty("jcifs.smb.client.soTimeout", "60000")
            setProperty("jcifs.smb.client.connTimeout", "20000")
        }

        val baseCtx = BaseContext(PropertyConfiguration(props))
        val cifsCtx: CIFSContext = if (usuario.isNotEmpty()) {
            baseCtx.withCredentials(NtlmPasswordAuthenticator(null, usuario, senha))
        } else {
            baseCtx.withAnonymousCredentials()
        }

        val smbFile = SmbFile(urlNormalizada, cifsCtx)
        if (!smbFile.exists()) {
            return@withContext Result.failure(Exception("Arquivo não encontrado em $urlNormalizada"))
        }

        val tamanhoRemoto = smbFile.length()
        val dataRemota = smbFile.lastModified()
        val nomeLimpo = urlNormalizada.substringAfterLast('/').ifEmpty { "update_temp.apk" }
        val arquivoCache = File(context.cacheDir, nomeLimpo)

        // Verifica se o arquivo já existe localmente com mesmo tamanho e timestamp
        val jaIdenticoNoCache = arquivoCache.exists() &&
                arquivoCache.length() == tamanhoRemoto &&
                arquivoCache.lastModified() == dataRemota

        if (jaIdenticoNoCache) {
            withContext(Dispatchers.Main) {
                onStatus("Arquivo idêntico já baixado! Pulando download...")
                onProgresso(1f, tamanhoRemoto / 1_048_576f, tamanhoRemoto / 1_048_576f, 0L, 0L)
            }
            if (!caminhoCopia.isNullOrBlank()) {
                try {
                    val arqDestino = File(caminhoCopia)
                    if (!arqDestino.exists() || arqDestino.length() != tamanhoRemoto) {
                        arqDestino.parentFile?.mkdirs()
                        arquivoCache.copyTo(arqDestino, overwrite = true)
                    }
                } catch (_: Exception) {
                }
            }
            return@withContext Result.success(arquivoCache)
        }

        if (arquivoCache.exists()) arquivoCache.delete()

        val inicioMs = SystemClock.elapsedRealtime()
        var ultimaAtualizacaoUiMs = 0L
        var bytesLidosTotal = 0L

        smbFile.inputStream.use { input ->
            FileOutputStream(arquivoCache).use { output ->
                val buffer = ByteArray(64 * 1024)
                var lidos: Int
                while (input.read(buffer).also { lidos = it } != -1) {
                    if (!isActive) break
                    output.write(buffer, 0, lidos)
                    bytesLidosTotal += lidos

                    val agoraMs = SystemClock.elapsedRealtime()
                    if (agoraMs - ultimaAtualizacaoUiMs >= 250L || bytesLidosTotal == tamanhoRemoto) {
                        ultimaAtualizacaoUiMs = agoraMs
                        val decorridoMs = (agoraMs - inicioMs).coerceAtLeast(1L)
                        val segDecorridos = decorridoMs / 1000L

                        val segRestantes = if (tamanhoRemoto > 0 && bytesLidosTotal > 0) {
                            val bytesRestantes = (tamanhoRemoto - bytesLidosTotal).coerceAtLeast(0L)
                            val bytesPorMs = bytesLidosTotal.toDouble() / decorridoMs.toDouble()
                            ((bytesRestantes / bytesPorMs) / 1000.0).toLong()
                        } else {
                            -1L
                        }

                        val pct = if (tamanhoRemoto > 0) bytesLidosTotal.toFloat() / tamanhoRemoto else 0f
                        withContext(Dispatchers.Main) {
                            onProgresso(
                                pct,
                                bytesLidosTotal / 1_048_576f,
                                tamanhoRemoto / 1_048_576f,
                                segDecorridos,
                                segRestantes
                            )
                        }
                    }
                }
                output.flush()
            }
        }

        if (tamanhoRemoto > 0 && bytesLidosTotal != tamanhoRemoto) {
            arquivoCache.delete()
            return@withContext Result.failure(
                Exception("Cópia incompleta: $bytesLidosTotal de $tamanhoRemoto bytes.")
            )
        }

        // Salva a mesma data de modificação do arquivo remoto para comparação futura
        if (dataRemota > 0) {
            arquivoCache.setLastModified(dataRemota)
        }

        if (!caminhoCopia.isNullOrBlank()) {
            try {
                val arqDestino = File(caminhoCopia)
                arqDestino.parentFile?.mkdirs()
                arquivoCache.copyTo(arqDestino, overwrite = true)
            } catch (_: Exception) {
            }
        }

        Result.success(arquivoCache)
    } catch (e: Exception) {
        Result.failure(e)
    } finally {
        if (wifiLock.isHeld) wifiLock.release()
        if (wakeLock.isHeld) wakeLock.release()
    }
}

internal suspend fun instalarApkInteligente(context: Context, arquivoApk: File): String =
    withContext(Dispatchers.IO) {
        var processo: Process? = null
        try {
            if (Shizuku.pingBinder()) {
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    Shizuku.requestPermission(1001)
                    withContext(Dispatchers.Main) {
                        instalarApkPadrao(context, arquivoApk)
                    }
                    return@withContext "Permissão do Shizuku solicitada. Abrindo instalador padrão..."
                }

                val tamanho = arquivoApk.length()
                val metodoNewProcess = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java
                ).apply {
                    isAccessible = true
                }

                processo = metodoNewProcess.invoke(
                    null,
                    arrayOf("pm", "install", "-r", "-t", "-S", tamanho.toString()),
                    null,
                    null
                ) as Process

                arquivoApk.inputStream().use { input ->
                    processo.outputStream.use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                        output.flush()
                    }
                }

                val saida = processo.inputStream.bufferedReader().readText().trim()
                val erro = processo.errorStream.bufferedReader().readText().trim()
                val codigoSaida = processo.waitFor()

                if (codigoSaida == 0 && saida.contains("Success", ignoreCase = true)) {
                    return@withContext "✅ Atualizado silenciosamente via Shizuku!"
                } else {
                    return@withContext "Falha Shizuku ($codigoSaida): ${erro.ifEmpty { saida }}"
                }
            }
        } catch (_: Throwable) {
        } finally {
            processo?.destroy()
        }

        withContext(Dispatchers.Main) {
            instalarApkPadrao(context, arquivoApk)
        }
        "Cópia concluída! Abrindo instalador do sistema..."
    }


private fun instalarApkPadrao(context: Context, arquivoApk: File) {
    val uri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        arquivoApk
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
