# Guia de Configuração: Shizuku + UpdateApk (Exemplo em HyperOS / MIUI)

Este guia reúne todas as etapas necessárias para habilitar as **Opções do Desenvolvedor**, iniciar o **Shizuku** sem computador e liberar a instalação silenciosa de pacotes `.apk` em aparelhos **Xiaomi, Redmi e POCO** (evitando o erro `INSTALL_FAILED_USER_RESTRICTED`).

---

## Pré-requisitos

* Aparelho Xiaomi / Redmi / POCO com **MIUI 12+** ou **HyperOS** (Android 11 ou superior).
* **Conta Mi** conectada ao aparelho *(exigida pela Xiaomi para liberar a opção "Instalar via USB")*.
* Conexão **Wi-Fi** ativa *(dados móveis ativos temporariamente podem ser solicitados pela Xiaomi apenas no momento de ativar a chave "Instalar via USB")*.
* Aplicativo **Shizuku** instalado (disponível na Google Play Store ou GitHub oficial).

---

## Passo 1: Ativar as Opções do Desenvolvedor

1. Abra as **Configurações** do aparelho.
2. Toque em **Sobre o telefone** (primeira opção da lista).
3. Toque **7 vezes seguidas** sobre **Versão do OS** (no HyperOS) ou **Versão do MIUI** até aparecer a mensagem *"Você agora é um desenvolvedor!"*.
4. Volte para a tela inicial das **Configurações**.

---

## Passo 2: Configurar Depuração e Permissões de Instalação

1. Vá em **Configurações → Configurações adicionais → Opções do desenvolvedor**.
2. Role até a seção **Depuração** e ative as seguintes chaves (aceitando os avisos de contagem regressiva de 10 segundos):
   * **Depuração USB:** `Ativado`
   * **Instalar via USB:** `Ativado` *(essencial para evitar o erro `INSTALL_FAILED_USER_RESTRICTED` no Shizuku)*
   * **Depuração USB (Configurações de segurança):** `Ativado` *(permite que o Shizuku instale pacotes e conceda permissões via shell)*
   * **Depuração sem fio:** `Ativado` *(marque "Sempre permitir nesta rede" na janela de confirmação)*

> **Nota sobre Conta Mi:** Caso o sistema peça para fazer login na Conta Mi ou ligar os dados móveis ao tentar ativar **Instalar via USB**, conclua o login/ativação uma única vez. Depois de ativada, a opção permanece salva mesmo usando apenas Wi-Fi.

---

## Passo 3: Parear e Iniciar o Shizuku (Sem PC)

1. Abra o aplicativo **Shizuku**.
2. Na seção **Iniciar via depuração sem fio**, toque em **Pareamento** (ou *Pairing*).
3. Toque em **Opções do desenvolvedor** (atalho exibido pelo próprio Shizuku).
4. Entre em **Depuração sem fio** e toque em **Parear dispositivo com código de pareamento**.
5. Um código de **6 dígitos** aparecerá na tela:
   * Puxe a barra de notificações do Android.
   * Na notificação do Shizuku (*"Serviço de pareamento encontrado"*), toque em **Inserir código de pareamento**, digite os 6 dígitos e confirme.
6. Volte ao aplicativo **Shizuku** e toque em **Iniciar**.
7. Aguarde alguns segundos até o topo da tela exibir **`Shizuku está em execução`**.

---

## Passo 4: Autorizar o UpdateApk

1. Abra o aplicativo **UpdateApk**.
2. No canto superior direito, verifique a pílula de status:
   * Se estiver escrito **`● Modo Normal`**, toque diretamente sobre a pílula.
   * Na janela *"Permitir que UpdateApk acesse o Shizuku?"*, selecione **Permitir sempre**.
3. A pílula mudará para **`● Shizuku • Silencioso`** (verde), indicando que as atualizações serão instaladas automaticamente sem abrir caixas de diálogo.

---

## Comportamento ao Reiniciar o Celular

Por segurança do Android, o serviço de **Depuração sem fio** é encerrado sempre que o aparelho é reiniciado:

1. Não é necessário parear novamente (o pareamento já fica salvo).
2. Basta ativar **Depuração sem fio** nas *Opções do desenvolvedor*, abrir o **Shizuku** e tocar em **Iniciar**.
3. Caso esqueça de iniciar o Shizuku, o **UpdateApk** detecta o modo inativo e abre o instalador padrão do Android automaticamente.

---

## Solução Rápida de Problemas

| Sintoma / Mensagem | Causa | Solução |
| :--- | :--- | :--- |
| `INSTALL_FAILED_USER_RESTRICTED` | A chave **Instalar via USB** está desligada na MIUI/HyperOS. | Ative **Instalar via USB** e **Depuração USB (Configurações de segurança)** no Passo 2. |
| Notificação de pareamento não aparece | Estilo de notificação da MIUI ocultando o campo de resposta. | Vá em **Configurações → Notificações e Centro de controle → Estilo de notificação** e mude temporariamente para **Android** durante o pareamento. |
| Shizuku fecha sozinho em segundo plano | Economia de bateria agressiva da Xiaomi. | Segure o ícone do **Shizuku → Informações do app → Economia de bateria** e selecione **Sem restrições**. |
