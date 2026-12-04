# UpdateApk • Instalador Local via Rede Windows (SMB)

Aplicativo Android desenvolvido em **Kotlin** e **Jetpack Compose** para agilizar testes e atualizações de pacotes `.apk` diretamente a partir de pastas compartilhadas na rede local (Windows/Samba), sem necessidade de servidores HTTP intermediários ou cabos USB.

---

## Principais Funcionalidades

* **Transferência Direta SMB2 / SMB3:** Conecta-se diretamente a compartilhamentos de rede (`smb://IP/pasta`) com suporte a autenticação por usuário/senha ou acesso anônimo.
* **Instalação Silenciosa via Shizuku (com Fallback):**
  * **Modo Silencioso (`Shizuku • Silencioso`):** Quando o serviço do Shizuku está ativo e autorizado, instala ou atualiza o pacote em segundo plano (`pm install -r -S`) sem exibir diálogos de confirmação.
  * **Modo Normal (`Modo Normal`):** Caso o Shizuku esteja inativo, utiliza automaticamente o `FileProvider` nativo para abrir o instalador padrão do Android.
  * **Indicador Interativo na Barra Superior:** Exibe o status do Shizuku em tempo real e permite solicitar permissão com um toque.
* **Histórico Rápido de Perfis:** Salva automaticamente os últimos 10 APKs e pastas utilizados em um menu suspenso para alternar entre projetos com 1 toque.
* **Monitoramento e Controle:** Barra de progresso em tempo real com cálculo de **tempo decorrido**, **tempo restante estimado**, opção de **cancelamento imediato** e retenção de tela (`keepScreenOn`) + `WakeLock`/`WifiLock` durante a cópia.
* **Tema Escuro Nativo:** Interface em paleta escura com alto contraste e suporte a rotação de tela sem interromper transferências em andamento.

---

## Tecnologias e Dependências Principais

| Dependência | Artefato / Pacote | Finalidade |
| :--- | :--- | :--- |
| **Jetpack Compose + Material 3** | `androidx.compose.material3` | Construção da interface declarativa em tema escuro e componentes reativos. |
| **jCIFS-NG** | `eu.agno3.jcifs:jcifs-ng:2.1.10` | Cliente SMB2/SMB3 puro em Java para leitura direta de arquivos na rede Windows. |
| **Shizuku API & Provider** | `dev.rikka.shizuku:api:13.1.5`<br>`dev.rikka.shizuku:provider:13.1.5` | Comunicação via Binder com privilégios de `shell` para instalação silenciosa de APKs. |
| **Kotlin Coroutines** | `kotlinx.coroutines` | Execução assíncrona de I/O (`Dispatchers.IO`), cancelamento cooperativo e atualização de progresso. |
| **AndroidX Core (`FileProvider`)** | `androidx.core:core-ktx` | Compartilhamento seguro do APK baixado no `cacheDir` com o instalador de pacotes do sistema. |

---

## Permissões e Configurações no `AndroidManifest.xml`

* `android.permission.INTERNET` — Comunicação com o servidor SMB na rede local.
* `android.permission.WAKE_LOCK` — Evita suspensão da CPU e do Wi-Fi durante a transferência.
* `android.permission.REQUEST_INSTALL_PACKAGES` — Permite disparar a instalação de pacotes `.apk`.
* `rikka.shizuku.ShizukuProvider` — Provedor para recebimento de Binder e permissão do Shizuku.
* `androidx.core.content.FileProvider` — Exposição segura de URI para o instalador padrão do Android.
* `android:configChanges="orientation|screenSize|screenLayout|keyboardHidden"` — Mantém a `MainActivity` ativa ao girar o aparelho durante uma transferência.

---

## Como Usar

1. **Compartilhe a pasta no Windows** onde os arquivos `.apk` são gerados (ex.: `\\192.168.0.13\rascunho`).
2. Abra o **UpdateApk** no Android e informe:
   * **Arquivo APK:** Nome do pacote (ex.: `Xplates-debug.apk` — a extensão `.apk` é adicionada automaticamente se omitida).
   * **Pasta de Origem (SMB):** Caminho da pasta compartilhada (ex.: `smb://192.168.0.13/rascunho`).
   * **Usuário e Senha:** Credenciais do Windows (deixe em branco se o compartilhamento for público).
3. *(Opcional)* Toque na pílula **Modo Normal** no canto superior direito para autorizar o **Shizuku** e habilitar a instalação sem cliques. No computador, use: curl -s "http://%CELULAR_IP%:%UPDATEAPK_PORTA%/atualizar" para instalação silenciosa.
4. Toque em **Atualizar** e aguarde a conclusão.

---

## Solução de Problemas Comuns

### 1. Falha de conexão ou arquivo não encontrado (`SmbException`)
* **Rede Privada no Windows:** Verifique se o perfil de rede Wi-Fi no Windows está definido como **Rede Privada** (em *Rede Pública*, o Firewall do Windows bloqueia a porta TCP `445` do SMB).
* **Permissões da Pasta:** Nas propriedades da pasta compartilhada no Windows, confira tanto a aba **Compartilhamento** (*Compartilhamento Avançado → Permissões*) quanto a aba **Segurança** para garantir leitura ao usuário informado.
* **IP Dinâmico:** Se o IP do PC mudar após reiniciar o roteador, atualize o endereço no campo **Pasta de Origem (SMB)** ou configure reserva de DHCP no roteador.

### 2. Shizuku permanece em `Modo Normal` após reiniciar o celular
* O serviço em segundo plano do Shizuku é encerrado sempre que o Android é reiniciado (em aparelhos sem Root).
* Abra o app **Shizuku**, ative a **Depuração sem fio** nas *Opções do Desenvolvedor* e toque em **Iniciar**. Assim que o serviço subir, a pílula no **UpdateApk** mudará automaticamente para **`Shizuku • Silencioso`**.

### 3. Erro `INSTALL_FAILED_UPDATE_INCOMPATIBLE` ao atualizar
* Ocorre quando o APK instalado no aparelho foi assinado com uma chave diferente da nova build (por exemplo, alternar entre build `debug` e `release` ou compilar em outro computador com `debug.keystore` diferente).
* Desinstale a versão anterior do aplicativo no celular uma única vez e rode a atualização novamente.

### 4. Permissão de "Instalar apps desconhecidos" bloqueada
* No Android 8+, conceda a permissão **Permitir desta fonte** para o **UpdateApk** quando solicitado na primeira instalação pelo modo normal.
