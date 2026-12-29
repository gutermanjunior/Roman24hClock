# Roman 24h Clock Day-Night | Fase 2 • toque nas coordenadas

27/12/2026 · consolidated experimental record · final branch validation completed

## Base e alcance

Arquivo Roman24hClock_baseline.zip, comentário Git d06b6e58e5234fd87a34e61156ca48e2b38ad12b.
SHA-256 f4b98dab921a6ca79576fe06c4e362b6445913d88a420c52e8fd3ef93690d453.
Branch informada pelo autor `feature/manual-location-refresh`. O arquivo não contém .git, alterações não commitadas, configuração do Android Studio ou identificação da revisão instalada. A consulta à branch remota não retornou correspondência. Conferir no Windows antes de aplicar. Nenhum push, troca de branch ou mudança de versão.

Os apps declaram 1.0 (1), minSdk 33, compile/target 37. Provider Java 17, AGP 9.5.3, wrapper 9.6.0, catálogo Kotlin 2.1.10 (plugin JVM), AndroidX Wear 1.3.0, Play Services Location 21.4.0, coroutines 1.10.1, JUnit 4.13.2. São versões declaradas. A resolução não foi comprovada. A única biblioteca nova é coroutines-test com a versão do catálogo, para testes.

Previous installation reports and emulator tests involving simulated location from earlier revisions are not considered evidence of the final implementation. The isolated observation at 18:54 also does not validate the current acquisition implementation.

In the final revision of this branch, both debug APKs were successfully built and installed on the Samsung Galaxy Watch 6 running Android 16 (API 36). Automatic location acquisition was also observed on the physical device.

No paired battery-consumption measurements have been performed for this revision.

## Contrato e decisões

* O provedor é um único processo. O WFF 1 permanece declarativo. O sistema envia o tipo e uma instância, sem garantia de igualdade entre ID da instância e slotId. RANGED_VALUE é o arco passivo. LONG_TEXT fornece posição, LOC / ATUALIZ… ou TOQUE P/ / TENTAR e o mesmo PendingIntent explícito, imutável, dirigido a receiver não exportado. SHORT_TEXT fornece CONFIG. apenas se faltar permissão básica ou em segundo plano. Quando só há permissão básica, o arco pode usar um fix válido, mas CONFIG. ocupa o espaço das coordenadas. O launcher continua disponível. A recusa do acesso em segundo plano pode exigir Ajustes do sistema. Nunca iniciar Activity por falha da busca.
* Slot 2 ocupa x=155..295, y=118..162. Slot 3 ocupa x=145..305, y=122..158. O provedor evita dois conteúdos acionáveis simultâneos. O estado EMPTY, o período de transição entre callbacks e a área oculta por showCoordinates precisam de teste físico. Se houver toque invisível ou interceptação, revisar os limites no WFF antes de liberar. Não assumir que transparência elimina a área sensível.
* Recepção no thread principal, admissão sincronizada curta, goAsync, SupervisorJob e IO. O prazo de 7 s parte do recebimento e desconta a preparação. O finally encerra o estado, solicita atualização e chama finish. Não há garantia de tempo real para Binder, armazenamento ou despacho. A morte do processo descarta cooldown, estado e pedidos. O próximo callback reconstrói pelo cache. Não há trabalho periódico extra.
* INF-01. RefreshGate em Java 17 permite testar a política real isoladamente com o compilador disponível. Kotlin coordena as corrotinas. Há uma promessa por vez para automático, configuração e manual. Se já existe busca, o toque acompanha sem promover a prioridade nem vibrar. Resultado compartilhado antigo pode ser válido para o arco e insuficiente para o pedido manual. Um seguidor que expira não cancela o líder. Se o líder é cancelado, publica CANCELLED, libera o voo e propaga o cancelamento. A configuração explícita pode participar do voo. Uma leitura automática durante o manual usa o snapshot sem esperar o voo. O primeiro carregamento de preferências pode bloquear em IO. Em memória a referência é volátil. O par chave/estado solar é protegido em conjunto.
* INF-02/03. Ciclo crescente, aceitação no despacho principal, uma confirmação adicional por ciclo e um lembrete por cooldown. Nenhum Toast de início. Clique apenas para o dono manual, sujeito a DND, preferência tátil, disponibilidade e duração da operação. Uma conclusão muito rápida pode suprimir o clique pendente. EFFECT_CLICK com USAGE_TOUCH, alternativa 35 ms se não suportado. Sem flags para ignorar preferências. Foi escolhido LOC / ATUALIZ… porque não se pode contar com o Toast. O host pode juntar atualizações e omitir a transição. O resultado é um Toast curto sujeito à política do sistema. Sem Toast, a restauração das coordenadas não distingue falha de posição mantida.
* INF-04. Consulta manual COARSE / BALANCED, máximo histórico de 30 s, duração pedida de 5,5 s. Alternativas nativa fused e última posição Play Services limitadas a 5 min. NEW_FIX significa horário monotônico do retorno de current posterior ao início, sem provar medição GNSS exclusiva. RECENT_FIX veio de histórico. UNCHANGED indica mesmo bucket. Uma posição recente diferente gera “Posição recente usada”. Falha com cache preservado continua falha. DISABLED indica localização global desligada. NO_FIX inclui retorno nulo, fonte indisponível ou erro sem alternativa. TIMEOUT é o prazo externo, não todo retorno nulo do Fused.
* Cache anterior válido até 24 h inclusive, confortável até 2 h, política por epoch com tolerância de 5 s. Entrada nova exige relógio monotônico válido e hora real. Leitura após reinício ainda depende do relógio civil. Nunca substituir por fix mais antigo dentro do período válido. A revogação básica impede a entrega, sem apagar automaticamente o arquivo privado. O manifesto já desabilitava backup. Não registrar coordenadas em logs. O automático continua com intervalo solicitado de 7200 s, last de 6 h, nativo válido e LOW_POWER de 6 s, backoff de 15 min a 6 h. Novo teto de 10 s na cascata automática. O cooldown manual de 60 s começa no resultado, inclusive falha. Nos primeiros 7 s depois dele, callbacks ordinários retornam só cache para evitar reaquisição provocada pelo redesenho. Pode adiar um callback periódico coincidente. A solicitação de atualização não assegura renderização imediata.
* INF-05. ManualRefreshTest captura o CancellationToken real passado ao substituto da chamada e verifica isCancellationRequested no timeout e no cancelamento do dono. Não comprova desligamento de hardware. INF-06. POST_NOTIFICATIONS só em debug, sem diálogo novo. Toast de texto não equivale a publicar notificação. AOSP contém verificações de supressão e o Android limita frequência. O resultado Samsung exige A/B. Não pedir FINE nem contornar restrições. O receiver exige COARSE e BACKGROUND por cautela, pois um toque não garante contexto de localização em primeiro plano. No relógio pareado a origem pode ser o telefone.

## Precisão e custo

Para distância leste-oeste de 1 km e raio terrestre 6371 km, Δλ = 1/(6371 cos φ) rad. A 23,55°, 86400 Δλ/(2π) ≈ 2,35 s e o mostrador gira ≈ 0,0098°. Isso estima a parcela longitudinal, sem limitar o erro de nascer/pôr devido à latitude, sobretudo perto dos polos. A grade de 0,01° tem lados de aproximadamente 1,11 km e 1,11 cos φ km. Duas leituras próximas de uma borda podem cair em células distintas. A exibição arredonda a 1′ e pode mudar dentro da célula ou permanecer igual entre células. O motor reutiliza estado por célula, data e fuso na instância do serviço. Só introduzir histerese se oscilações medidas justificarem. Registrar contagens de recálculo, nunca posições.

## Aplicar no Windows

Extrair o ZIP de entrega fora do projeto. Usar o patch ou a pasta de alterações, nunca ambos. A partir da raiz do projeto, ajustar o caminho abaixo. Interromper se houver divergência de SHA, branch, mudanças nos mesmos arquivos ou falha no check. Não usar reset ou checkout forçado.

```powershell
git status --short --branch
git rev-parse HEAD
git log -5 --oneline
git describe --tags --always --dirty
$patch = "$HOME\Downloads\Roman24hClock_Fase2\manual-refresh.patch"
git apply --check $patch
if ($LASTEXITCODE -eq 0) { git apply $patch }
git status --short
.\tools\manual_refresh\Validate.ps1
```

O script não instala por padrão. Antes de instalar, guardar o APK anterior assinado com a mesma chave, conferir versão e identidade. Só atualizar o provedor se o mostrador instalado já usar o contrato deste ZIP. Não desinstalar em caso de assinatura diferente. Para desfazer o patch sem outras edições, usar git apply -R --check e depois git apply -R. Restaurar o APK anterior com adb install -r somente se compatível.

```powershell
adb devices -l
$watch = '<serial completo>'
$pkg = 'com.example.roman24hclock.provider'
.\tools\manual_refresh\Validate.ps1 -WatchSerial $watch -InstallProvider
adb -s $watch shell getprop ro.build.fingerprint
adb -s $watch shell dumpsys package $pkg | Select-String 'versionName|versionCode|POST_NOTIFICATIONS|ACCESS_COARSE_LOCATION|ACCESS_BACKGROUND_LOCATION'
adb -s $watch logcat -v time -s SolarRefresh SolarLocationRepo SolarComplication
```

Se o host ainda fornecer dados antigos, abrir uma vez o aplicativo de configuração e aguardar o retorno ao mostrador. Confirmar se o novo toque chega ao receiver. Esta etapa de configuração é separada do ensaio cotidiano.

## Matriz de validação no Watch 6

Registrar para cada rodada SHA, variante, firmware, hora, permissões, telefone pareado, resultado esperado e observado, vídeo sem coordenadas pessoais e logs filtrados. Reprovar abertura de Activity no toque comum, perda do arco válido, sucesso por mera leitura do cache privado ou duas aquisições concorrentes.

**A · Toast**. Anotar concessão inicial. Executar separadamente, com uma rodada de toque após cada comando e após expirar o cooldown. Restaurar o estado original no fim. Uma revogação pode reiniciar o processo. Conferir novamente as permissões e aguardar o provedor estabilizar.

```powershell
adb -s $watch shell pm revoke $pkg android.permission.POST_NOTIFICATIONS
adb -s $watch shell pm grant $pkg android.permission.POST_NOTIFICATIONS
```

Registrar duração, ícone, posição, corte, flash e supressão. “toast requested” só prova tentativa. Repetir com DND e háptica desativada. Testar permissão básica ausente, básica isolada e ambas. Confirmar configuração explícita e ausência de diálogo automático.

**B · Rajada**. Quatro toques em menos de 1 s. Durante busca lenta esperar uma aquisição, no máximo um clique solicitado, uma confirmação e um resultado. Verificar LOC tocável e retorno a graus/minutos. Repetir com coordenadas ocultas e AOD, sem presumir entrega do toque em ambiente.

**C · Cooldown**. Tocar em +1, +6, +15, +59 e +61 s após o resultado. Esperar silêncio inicial, no máximo um aviso antes de +60 e nova aceitação em +61. Repetir após falha, com aviso de espera sem sucesso fictício.

**D · Falhas**. Executar testes de tempo virtual. No aparelho, desativar e restaurar localização pelos Ajustes e observar DISABLED ou bloqueio do sistema. Testar com e sem cache válido, expiração, revogação e reinício. Não inferir timeout pela perda de rádio. Verificar se a entrega final substitui o estado ocupado.

**E · Concorrência**. Sobrepor um toque a callbacks automáticos e repetir em ordem inversa. Contar linhas acquisition start, modo e ciclo. Verificar continuação do líder após timeout do seguidor. Conferir que nenhuma atualização automática isolada gera feedback. Observar arco durante toda a busca.

**F · Autonomia**. Alternar base e candidata em janelas pareadas de 8–12 h, primeiro sem toques, depois com roteiro fixo de toques, repetir em ordem inversa. Manter mostrador, AOD, luminosidade, uso, Wi-Fi, Bluetooth, conexão ao celular, permissões, carga inicial, temperatura e depuração equivalentes. Evitar logcat contínuo durante a medição. Medir pontos percentuais de carga por hora, registrar dispersão entre pares e resolução do indicador. Não concluir ganho se a diferença for comparável ao ruído.

| Rodada | SHA / OS | Condição | Duração | Carga inicial e final | Buscas / feedback | Resultado e evidência |
|---|---|---|---|---|---|---|
| A–F | pendente | | | | | |

## Validation Evidence and Reconciliation

### Preliminary Reference Package Checks

- Four scenarios from the Java `GateChecks` class were executed using JVM 21 with Java source and target compatibility set to 17, including 100 rounds of 64 concurrent calls. All scenarios passed. The local compiler emitted a system modules warning when targeting Java 17.
- All 21 Python comparator tests passed. These tests were independent of the Android integration.
- During the preliminary reference package inspection, Gradle execution was interrupted while downloading Gradle 9.6.0 due to `Network is unreachable`. This limitation applied to the initial package inspection and does not represent the subsequent validation results obtained from the final branch revision.

### Final Validation of `feature/manual-location-refresh`

According to the validation performed by the author on the final branch revision on December 27, 2026:

- Gradle Wrapper 9.6.0 build completed successfully.
- All 79 actionable Gradle tasks completed successfully.
- The solar-engine test task completed successfully.
- The solar-provider unit test task completed successfully.
- `RefreshGateTest`: 4 tests passed.
- `ManualRefreshTest`: 5 tests passed.
- `LocationPolicyEngineTest`: 7 tests passed.
- All 16 reported provider tests passed, with no skipped tests.
- Both debug APKs were successfully assembled.
- Both APKs were successfully installed on the Samsung Galaxy Watch 6 running Android 16 (API 36).
- Automatic location acquisition was observed on the physical device.

These results supersede the connectivity limitation recorded during the preliminary package inspection for the final branch revision. This section records the validation results reported by the author; complete execution logs are not attached to this document.

### Remaining Physical Device Experiments

Successful compilation, automated testing, APK installation and observation of automatic location acquisition do not constitute completion of all manual interaction experiments.

The following experiments remain pending:

- Manual tap interaction and visual continuity.
- Toast behavior under different notification permission configurations.
- Haptic feedback and repeated-touch handling.
- Concurrent manual and automatic location acquisitions on physical hardware.
- Controlled timeout and failure recovery.
- Solar arc preservation during active location acquisition.
- Comparative battery-consumption measurements.

No paired battery-consumption measurements are currently available. The implementation can proceed as a functional development baseline into subsequent validation cycles, but it must not yet be considered release-ready.

## Referências primárias

- [Android • BroadcastReceiver e goAsync](https://developer.android.com/reference/android/content/BroadcastReceiver) e [PendingIntent](https://developer.android.com/reference/android/app/PendingIntent)
- [AndroidX • ação do LONG_TEXT](https://developer.android.com/reference/androidx/wear/watchface/complications/data/LongTextComplicationData.Builder) e [atualização](https://developer.android.com/reference/androidx/wear/watchface/complications/datasource/ComplicationDataSourceUpdateRequester)
- [WFF • ComplicationSlot](https://developer.android.com/reference/wear-os/wff/complication/complication-slot)
- [Wear OS • localização](https://developer.android.com/training/wearables/apps/location-detection) e [Google Play services • FLP](https://developers.google.com/android/reference/com/google/android/gms/location/FusedLocationProviderClient)
- [Toast](https://developer.android.com/reference/android/widget/Toast), [permissão de notificações](https://developer.android.com/develop/ui/compose/notifications/notification-permission) e [AOSP • NotificationManagerService](https://android.googlesource.com/platform/frameworks/base/+/master/services/core/java/com/android/server/notification/NotificationManagerService.java)
- [Vibrator](https://developer.android.com/reference/android/os/Vibrator) e [VibrationAttributes](https://developer.android.com/reference/android/os/VibrationAttributes)
