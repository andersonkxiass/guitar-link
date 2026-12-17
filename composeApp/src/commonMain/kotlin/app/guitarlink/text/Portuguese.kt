package app.guitarlink.text

import app.guitarlink.rig.DeviceKind

object Portuguese : Strings {
    override val engineUnavailable = "Motor de áudio indisponível"
    override val connecting = "Conectando…"
    override val live = "Ao vivo"
    override val connectedSilent = "Conectado · som desligado"
    override val noConnection = "Sem conexão"
    override val waitingForInterface = "Aguardando interface"

    override fun interfaceFound(name: String) = "$name foi conectada. Usar como entrada da guitarra?"
    override val use = "Usar"
    override val notNow = "Agora não"
    override val tryAgain = "Tentar de novo"
    override val feedbackWarning = "Microfone e alto-falantes internos juntos dão microfonia. Use fones ou a saída da interface para ouvir."
    override val wirelessWarning = "Fones Bluetooth atrasam o som em 100–200 ms. Para tocar, use fones com fio na interface."

    override val input = "Entrada"
    override val chooseInput = "Escolha a interface"
    override val channel = "Canal"
    override val gain = "Ganho"
    override val guitar = "Guitarra"
    override val off = "Desligada"
    override val offHint = "Conecte a interface para começar."
    override val clipping = "Saturando"
    override val clippingHint = "Abaixe o ganho na interface."
    override val noSignal = "Sem sinal"
    override val noSignalHint = "Toque uma corda; confira o cabo e o ganho da interface."
    override val lowSignal = "Sinal baixo"
    override val lowSignalHint = "Suba o ganho na interface."
    override val goodLevel = "Nível bom"
    override val goodLevelHint = "A guitarra está chegando bem."

    override val output = "Saída"
    override val chooseOutput = "Escolha onde ouvir"
    override val listen = "Ouvir"
    override val volume = "Volume"
    override val limiter = "Limitador"
    override val mutedByFeedback = "Desligada para não dar microfonia."
    override val switchOnToHear = "Ligue a chave para ouvir a guitarra."
    override val limiterSquashing = "O som fica mais espremido. Baixe o volume aqui ou aumente no Mac."
    override val limiterWorking = "Protegendo contra estouro."
    override val limiterIdle = "Sem estouro: os picos ficam abaixo de −1 dB."
    override fun doubleSound(device: String) =
        "A $device já toca o próprio som nos fones e saídas dela; o app soma uma cópia atrasada por cima " +
            "e o timbre embola. Para tocar pelo Mac, escolha aqui os fones ou alto-falantes do Mac."

    override val tuner = "Afinador"
    override val playAString = "Toque uma corda"
    override val flat = "Grave"
    override val inTune = "Afinado"
    override val sharp = "Agudo"

    override val chain = "Cadeia"
    override val amp = "Amp"
    override val cab = "Caixa"
    override val loadAmp = "Carregar modelo .nam"
    override val loadCab = "Carregar IR .wav"
    override val loading = "Carregando…"
    override val waitingForAudio = "Aguardando áudio"
    override val cpuAtLimit = "O amp está no limite da CPU: aumente o buffer para evitar estalos."
    override val whereToFindAmps = "Modelos gratuitos de amps reais: tonehunt.org. Se o modelo não incluir caixa, carregue uma IR."
    override fun remove(slot: String) = "Remover $slot"
    override fun wrongRate(trainedAt: String) =
        "Este modelo foi treinado em $trainedAt e a interface está em outra taxa: o timbre vai soar diferente."
    override val pickAmpTitle = "Escolha um modelo de amp (.nam)"
    override val pickCabTitle = "Escolha uma caixa (.wav ou .nam)"

    override val latency = "Latência"
    override val great = "Ótima"
    override val fair = "Boa"
    override val high = "Alta"
    override val buffer = "Buffer"
    override fun samples(count: Int) = "$count amostras"
    override val oneClock = "entrada e saída sincronizadas num relógio único"
    override val twoDevices = "entrada e saída em aparelhos diferentes"
    override fun dropouts(count: Int) = "$count falhas de áudio. Ouviu estalos? Aumente o buffer"

    override fun kind(kind: DeviceKind) = when (kind) {
        DeviceKind.INTERFACE -> "Interface"
        DeviceKind.BUILT_IN -> "Interno"
        DeviceKind.WIRELESS -> "Sem fio"
        DeviceKind.VIRTUAL -> "Virtual"
        DeviceKind.PHONE -> "iPhone"
        DeviceKind.OTHER -> "Outro"
    }

    override val noInputFound = "Nenhuma entrada de áudio encontrada."
    override val allowMicrophone = "Permita o acesso ao microfone para ouvir a guitarra."
    override val microphoneDenied =
        "Sem permissão de microfone. Libere em Ajustes do Sistema › Privacidade e Segurança › Microfone e tente de novo."
    override fun unplugged(device: String?) = "${device ?: "A interface"} foi desconectada."
    override fun reconnected(device: String) = "$device reconectada."
    override val fileNotRecognised = "Arquivo não reconhecido."
    override fun fileNotFound(path: String) = "Arquivo não encontrado: $path"
    override fun couldNotLoad(file: String?, reason: String?) = "Não foi possível carregar $file: $reason"
    override fun notConnected(device: String) = "$device não está mais conectada."
    override val engineMissing = "O motor de áudio não está disponível neste sistema."
    override fun noSuchChannel(device: String) = "$device não tem esse canal de entrada."
    override fun couldNotUse(input: String, output: String) = "Não foi possível usar $input → $output. Ela ainda está conectada?"
    override fun refusedToStart(device: String, status: Int) =
        "$device está conectada, mas não aceitou iniciar o áudio (OSStatus $status). " +
            "Desconecte e reconecte o cabo USB, de preferência direto no Mac, sem hub, e toque em Tentar de novo."
    override fun couldNotOpen(stage: String, status: Int) = "Falha ao abrir o áudio ($stage, OSStatus $status)."
}
