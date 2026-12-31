<div align="center">

# Roman 24h Clock — Day/Night

**Uma watch face de 24 horas para Wear OS, com representação astronômica dinâmica do ciclo dia/noite.**

[![Platform](https://img.shields.io/badge/platform-Wear%20OS-4285F4?logo=wearos&logoColor=white)](https://wearos.google.com/)
[![Watch Face Format](https://img.shields.io/badge/Watch%20Face%20Format-WFF%201-0F9D58)](https://developer.android.com/training/wearables/wff)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.10-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android SDK](https://img.shields.io/badge/Android%20SDK-37-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Status](https://img.shields.io/badge/status-protótipo%20funcional-yellow)](#status-do-projeto)

</div>

---

## Visão geral

O **Roman 24h Clock — Day/Night** é um projeto de watch face para Wear OS que combina um mostrador de 24 horas com uma representação visual da geometria solar local.

O mostrador utiliza algarismos romanos para representar o ciclo completo de 24 horas:

- **XII** corresponde a 00:00;
- **VI** corresponde a 12:00;
- **XXIV** corresponde a 24:00.

A região iluminada representa o período diurno; a região complementar representa o período noturno. A transição entre essas regiões é determinada pelos horários locais de nascer e pôr do sol, calculados a partir da data e das coordenadas geográficas.

O projeto migra para o **Watch Face Format (WFF)** o conceito visual desenvolvido originalmente no Facer, buscando preservar sua identidade gráfica enquanto substitui os horários solares fixos por dados astronômicos obtidos dinamicamente.

> **Ideia central:** a watch face não deve apenas exibir a hora. Ela deve representar, na mesma escala circular de 24 horas, a relação entre o tempo civil local e o ciclo solar observado na localização atual.

## Sumário

- [Visão geral](#visão-geral)
- [Demonstração conceitual](#demonstração-conceitual)
- [Status do projeto](#status-do-projeto)
- [Arquitetura](#arquitetura)
- [Fluxo de dados](#fluxo-de-dados)
- [Módulos](#módulos)
  - [`:solar-engine`](#solar-engine--motor-astronômico)
  - [`:solar-provider`](#solar-provider--integração-com-o-wear-os)
  - [`:watchface`](#watchface--interface-wff)
- [Fundamentação astronômica](#fundamentação-astronômica)
- [Estados solares](#estados-solares)
- [Localização e consumo de energia](#localização-e-consumo-de-energia)
- [Complication e contrato de dados](#complication-e-contrato-de-dados)
- [Tecnologias e dependências](#tecnologias-e-dependências)
- [Requisitos de desenvolvimento](#requisitos-de-desenvolvimento)
- [Compilação e testes](#compilação-e-testes)
- [Instalação e validação no relógio](#instalação-e-validação-no-relógio)
- [Estrutura do repositório](#estrutura-do-repositório)
- [Decisões de engenharia](#decisões-de-engenharia)
- [Limitações e pontos de atenção](#limitações-e-pontos-de-atenção)
- [Próximas etapas](#próximas-etapas)
- [Referências técnicas](#referências-técnicas)
- [Licenciamento e fontes](#licenciamento-e-fontes)

---

## Demonstração conceitual

A geometria solar depende da latitude, da longitude, da data e do fuso horário. Portanto, uma representação fixa não é suficiente para acompanhar corretamente o ciclo dia/noite em diferentes localidades e épocas do ano.

Por exemplo, a duração do dia em São Paulo varia ao longo do ano, enquanto localidades em latitudes elevadas podem apresentar períodos de dia polar ou noite polar.

A arquitetura atual separa o cálculo astronômico, a obtenção da localização e a apresentação visual para que essas responsabilidades possam evoluir independentemente.

## Status do projeto

A implementação descrita nesta documentação corresponde ao snapshot de desenvolvimento de **25 de dezembro de 2026**.

| Componente | Situação reportada |
|---|---|
| Projeto Android multi-módulo | Implementado |
| Motor astronômico Kotlin/JVM | Implementado |
| Cálculo solar baseado no algoritmo NOAA | Implementado |
| Estados `Normal`, `PolarDay`, `PolarNight` e `Unavailable` | Implementados |
| Testes unitários do motor astronômico | 7 testes aprovados |
| Provedor de localização para Wear OS | Implementado |
| Fluxo de permissões de localização | Implementado |
| Serviço de dados solares (*Complication Data Source*) | Implementado |
| Integração com a watch face WFF | Implementada |
| Compilação dos módulos | Sucesso reportado |
| Validação em Galaxy Watch 6 físico | Instalação e renderização ao vivo reportadas |

**Importante:** os resultados acima registram o estado informado durante a revisão do snapshot. Eles não substituem uma nova execução dos testes nem uma auditoria do código-fonte após alterações posteriores.

### Validações reportadas

- `:solar-engine:test`: **7/7 testes aprovados**.
- `:solar-provider:assembleDebug`: compilação concluída.
- `:watchface:assembleDebug`: compilação concluída.
- Galaxy Watch 6: instalação dos APKs, concessão de permissões, obtenção de localização aproximada e apresentação dos dados solares reportadas.

A compilação bem-sucedida, isoladamente, não garante que todos os estados astronômicos e todas as combinações de dados sejam representados corretamente na tela. Por isso, os testes de integração e a validação visual no dispositivo fazem parte do processo de desenvolvimento.

---

## Arquitetura

O projeto é organizado em três módulos, cada um com uma responsabilidade bem definida.

```mermaid
flowchart TB
    subgraph DEVICE["Galaxy Watch — Wear OS"]
        subgraph PROVIDER[":solar-provider"]
            LOC["LocationRepository"]
            PERM["PermissionActivity"]
            SERVICE["SolarComplicationService"]
        end

        subgraph ENGINE[":solar-engine"]
            MODELS["SolarModels"]
            CALC["SolarCalculator"]
            MAPPER["SolarGeometryMapper"]
        end

        subgraph FACE[":watchface"]
            XML["Watch Face Format (WFF)"]
            RENDER["Mostrador Roman 24h"]
        end
    end

    LOC --> SERVICE
    PERM --> LOC
    SERVICE --> CALC
    CALC --> MODELS
    CALC --> MAPPER
    SERVICE -->|"Complication Data"| XML
    XML --> RENDER
```

### Responsabilidades

| Módulo | Responsabilidade | Dependência principal |
|---|---|---|
| `:solar-engine` | Cálculo astronômico e transformação da geometria solar em ângulos do mostrador | Kotlin/JVM |
| `:solar-provider` | Localização, permissões, integração Android e publicação dos dados solares | Android / Wear OS / Google Play Services |
| `:watchface` | Apresentação visual e consumo dos dados recebidos | Watch Face Format v1 |

A separação segue uma distinção importante:

1. **Aquisição:** obter coordenadas geográficas válidas.
2. **Processamento:** calcular os eventos e a geometria solar.
3. **Distribuição:** disponibilizar os resultados à watch face.
4. **Apresentação:** converter os dados em elementos visuais.

O motor astronômico não precisa conhecer o Android. Da mesma forma, a watch face não precisa executar o algoritmo astronômico nem administrar diretamente a localização.

## Fluxo de dados

O fluxo esperado de atualização é:

```mermaid
sequenceDiagram
    participant OS as Wear OS
    participant P as SolarProvider
    participant L as LocationRepository
    participant E as SolarEngine
    participant C as Complication
    participant W as Watch Face

    OS->>P: Solicita dados da complication
    P->>L: Obtém coordenadas
    L-->>P: Latitude e longitude válidas
    P->>E: Calcula geometria para data e fuso local
    E-->>P: Estado solar e ângulos
    P->>C: Converte para ComplicationData
    C-->>W: Disponibiliza os dados
    W->>W: Renderiza arcos, terminador e horários
```

Se não houver coordenadas válidas ou se o cálculo não puder produzir um estado utilizável, o provedor deve informar a indisponibilidade em vez de fabricar horários ou posições solares.

---

## Módulos

### `:solar-engine` — motor astronômico

Biblioteca Kotlin/JVM independente do Android. Recebe coordenadas e informações temporais e produz os resultados necessários à representação solar.

#### Modelos principais

O módulo define estruturas para representar:

- `Coordinates`: latitude e longitude, com validação de faixa;
- `SolarGeometry`: informações geométricas utilizadas pela watch face;
- `SolarUnavailableReason`: motivos de indisponibilidade;
- `SolarState`: estado solar resultante do cálculo.

Os estados previstos são:

```kotlin
sealed interface SolarState {
    data class Normal(/* dados solares */) : SolarState
    data class PolarDay(/* dados solares */) : SolarState
    data class PolarNight(/* dados solares */) : SolarState
    data class Unavailable(/* motivo */) : SolarState
}
```

*O trecho acima é esquemático e serve para ilustrar a modelagem; não representa necessariamente a assinatura literal das classes no código.*

#### Componentes

| Arquivo | Responsabilidade |
|---|---|
| `SolarModels.kt` | Modelos de coordenadas, geometria, estados e indisponibilidade |
| `SolarCalculator.kt` | Cálculo dos eventos solares e identificação dos regimes polares |
| `SolarGeometryMapper.kt` | Conversão dos resultados astronômicos para os ângulos do mostrador |
| `SolarCalculatorTest.kt` | Testes unitários do cálculo |

#### Convenção angular do mostrador

A convenção documentada para o mostrador de 24 horas é:

- `XII` em \(0^\circ\);
- `XXIV` em \(180^\circ\).

O mapeamento utiliza a convenção identificada como `ER_R24_001`. Também é estabelecido o invariante:

\[
\text{nightStartAngleDeg}
\leq
\text{nightEndAngleDeg}
\]

Essa convenção é importante porque a geometria astronômica e a geometria gráfica não utilizam necessariamente a mesma origem angular nem o mesmo sentido de rotação.

#### Algoritmo solar

O cálculo utiliza um algoritmo baseado nas referências do **NOAA Solar Calculator**, adotando a altitude solar de referência:

\[
h_0=-0{,}8333^\circ
\]

Esse valor aproxima a condição convencional de nascer e pôr do sol, considerando o raio angular aparente do disco solar e a refração atmosférica próxima ao horizonte.

A implementação realiza a conversão dos eventos para o horário civil utilizando `ZoneId`, permitindo considerar o fuso horário aplicável à localização e à data.

### `:solar-provider` — integração com o Wear OS

Módulo Android responsável por obter a localização, administrar permissões e fornecer os dados solares à watch face por meio de um serviço de complication.

#### Componentes

| Arquivo | Responsabilidade |
|---|---|
| `LocationRepository.kt` | Obtenção, validação e persistência de coordenadas |
| `PermissionActivity.kt` | Fluxo de solicitação das permissões |
| `SolarComplicationService.kt` | Cálculo/orquestração e publicação dos dados solares |
| `AndroidManifest.xml` | Declaração de permissões e configuração do serviço |
| `build.gradle.kts` | Configuração do módulo e dependências |

#### Estratégia de localização

A implementação prioriza fontes de localização de baixo consumo e reutiliza dados recentes antes de solicitar uma nova aquisição.

A cascata descrita é:

1. Cache recente, com idade inferior a duas horas;
2. Google Play Services, por meio de `getLastLocation`;
3. Provedor `FUSED_PROVIDER` do `LocationManager`;
4. Solicitação de localização com `getCurrentLocation` e `PRIORITY_LOW_POWER`;
5. Última localização real persistida;
6. Estado indisponível, caso não exista uma coordenada válida.

A implementação não deve substituir uma localização ausente por coordenadas fictícias.

As coordenadas persistidas são armazenadas como representações de bits de valores `Double` no `SharedPreferences`.

#### Permissões

O projeto utiliza localização aproximada:

```xml
<uses-permission
    android:name="android.permission.ACCESS_COARSE_LOCATION" />

<uses-permission
    android:name="android.permission.ACCESS_BACKGROUND_LOCATION" />
```

A estratégia evita solicitar localização precisa por GPS como requisito para o cálculo solar.

O fluxo de permissão é dividido em etapas:

1. Solicitação de `ACCESS_COARSE_LOCATION`;
2. Obtenção inicial da localização em primeiro plano;
3. Solicitação de `ACCESS_BACKGROUND_LOCATION`, conforme o fluxo permitido pela versão do Android.

A concessão da permissão em segundo plano não garante uma execução pontual a cada duas horas. O agendamento efetivo continua sujeito às políticas do Android e do Wear OS, incluindo restrições de bateria e execução em segundo plano.

#### Atualização

O serviço declara:

```xml
android:updatePeriodSeconds="7200"
```

O intervalo configurado corresponde a duas horas.

Esse valor representa uma solicitação/configuração de atualização do provedor; não deve ser interpretado como garantia de execução exata em intervalos de 7.200 segundos. O sistema operacional controla o agendamento efetivo.

### `:watchface` — interface WFF

Módulo responsável pela watch face propriamente dita.

A implementação utiliza **Watch Face Format v1**, com:

```xml
hasCode="false"
```

Isso mantém a interface declarativa: o módulo apresenta os dados recebidos, sem incorporar o processamento astronômico ou a aquisição da localização.

#### Integração com a complication

O XML define um `ComplicationSlot` associado ao serviço `SolarComplicationService`.

Os dados recebidos são utilizados para representar:

- Arco diurno;
- Arco noturno;
- Posição das linhas do terminador;
- Horários de nascer e pôr do sol.

A implementação também prevê o tratamento dos estados polares, nos quais não existe uma transição convencional entre dia e noite. Nesses casos, as linhas do terminador devem ser ocultadas em vez de representar uma geometria inexistente.

#### Limpeza visual

As alterações descritas no snapshot incluem:

- Remoção das expressões solares fixas de São Paulo;
- Integração com o `ComplicationSlot`;
- Remoção de atributos redundantes do XML;
- Uniformização do peso tipográfico dos horários;
- Substituição da fonte dos algarismos romanos, sujeita à disponibilidade e à licença da fonte utilizada.

---

## Fundamentação astronômica

A geometria solar observada em uma localidade depende principalmente da latitude geográfica \(\phi\), da declinação solar \(\delta\) e da posição aparente do Sol ao longo do dia.

A declinação varia ao longo do ano devido à inclinação do eixo de rotação terrestre em relação ao plano orbital. A rotação da Terra determina a variação diária do ângulo horário.

Para uma aproximação geométrica, o ângulo horário \(H_0\) associado à altitude solar de referência \(h_0\) pode ser obtido por:

\[
\cos H_0 =
\frac{\sin h_0-\sin\phi\sin\delta}
{\cos\phi\cos\delta}
\]

Quando existe solução física no intervalo permitido:

\[
H_0 =
\arccos\left(
\frac{\sin h_0-\sin\phi\sin\delta}
{\cos\phi\cos\delta}
\right)
\]

A duração aproximada do dia solar, em horas, é:

\[
T_{\mathrm{dia}}=\frac{2H_0}{15^\circ}
\]

Nessa expressão, \(H_0\) deve estar em graus.

Essa relação é apresentada como fundamento geométrico simplificado. A implementação utiliza um algoritmo NOAA mais completo para determinar os eventos solares; portanto, as equações acima não devem ser confundidas com uma reprodução integral do algoritmo implementado.

### Por que utilizar \(h_0=-0{,}8333^\circ\)?

O centro geométrico do Sol ainda está ligeiramente abaixo do horizonte geométrico quando a borda superior do disco solar aparece no horizonte aparente. A convenção de aproximadamente \(-0{,}8333^\circ\) considera, de forma aproximada, o raio angular do disco solar e a refração atmosférica.

Essa definição é uma convenção astronômica prática para os horários de nascer e pôr do sol. Não representa uma previsão exata da aparência do horizonte em qualquer condição atmosférica.

---

## Estados solares

O motor não deve forçar todos os resultados a um par convencional de horários. Em latitudes elevadas, a geometria pode não apresentar nascer ou pôr do sol na data considerada.

| Estado | Interpretação | Tratamento visual esperado |
|---|---|---|
| `Normal` | Há nascer e pôr do sol convencionais | Exibir arco diurno/noturno e terminador |
| `PolarDay` | Sol permanece acima do horizonte durante todo o dia | Representar o regime de dia polar, sem transição convencional |
| `PolarNight` | Sol permanece abaixo do horizonte durante todo o dia | Representar o regime de noite polar, sem transição convencional |
| `Unavailable` | Não há dados suficientes ou válidos | Não fabricar horários ou geometria |

Essa modelagem explícita evita que resultados matemáticos sem solução física sejam artificialmente limitados (*clamped*) para produzir horários aparentemente válidos.

---

## Localização e consumo de energia

A localização aproximada é suficiente para a finalidade visual da watch face. A meta não é determinar a posição do usuário com precisão métrica, mas obter coordenadas adequadas ao cálculo dos horários solares.

A estratégia de baixo consumo procura:

- Reutilizar uma localização recente;
- Consultar a última localização conhecida antes de solicitar uma nova;
- Evitar exigir GPS de alta precisão;
- Persistir a última coordenada real disponível;
- Respeitar a revogação das permissões;
- Informar indisponibilidade quando não houver dados válidos.

A precisão final dos horários também depende da qualidade e da idade das coordenadas. Uma localização antiga pode deixar de representar adequadamente a posição atual do relógio, especialmente após deslocamentos geográficos.

---

## Complication e contrato de dados

No Wear OS, uma **complication** é um mecanismo padronizado para fornecer dados a uma watch face. Embora seja frequentemente utilizada para temperatura, bateria, agenda ou informações de saúde, também pode transportar dados específicos de uma aplicação.

Neste projeto, o serviço fornece informações solares à watch face por meio de `ComplicationData`.

### Tipo `RANGED_VALUE`

A implementação utiliza o tipo `RANGED_VALUE` para transportar os limites angulares utilizados na representação do arco.

Conceitualmente:

\[
\text{min}\leq x\leq\text{max}
\]

Os valores mínimo e máximo representam os limites do intervalo geométrico definido pelo provedor.

Para o estado `PolarDay`, foi descrito o uso de um intervalo pequeno, `0f..0.01f`, para evitar uma amplitude nula. Essa é uma decisão de codificação do dado e precisa ser validada em conjunto com a interpretação feita pelo XML da watch face.

### Ausência de dados

Quando não há informação válida, o serviço utiliza `NoDataComplicationData`.

Isso é preferível a fornecer horários ou coordenadas fictícias. A interface deve tratar a ausência de dados de maneira explícita e coerente.

### Ponto de atenção

O contrato entre o provedor e a watch face é uma fronteira crítica do sistema. É necessário verificar não apenas se os dados são aceitos pelo Wear OS, mas também se:

- Os limites angulares mantêm a convenção do mostrador;
- A normalização dos ângulos é consistente;
- Os estados polares são representados corretamente;
- Os textos de nascer e pôr do sol correspondem à data e ao fuso local;
- A ausência de dados não deixa elementos visuais residuais;
- O intervalo `0f..0.01f` não produz um arco indevido.

---

## Tecnologias e dependências

As tecnologias e versões registradas no snapshot incluem:

| Tecnologia | Versão/configuração reportada | Uso |
|---|---:|---|
| Kotlin | 2.1.10 | Linguagem dos módulos Kotlin |
| Android Gradle Plugin | 9.5.3 | Build Android |
| Gradle Wrapper | 9.6.0 | Automação de build |
| Android SDK | 37 | Compilação e alvo |
| Wear OS | API mínima 33 | Plataforma-alvo |
| Watch Face Format | v1 | Definição declarativa da watch face |
| Play Services Location | 21.4.0 | Serviços de localização |
| Wear Complications Data Source | 1.3.0 | Integração com complications |
| kotlinx-coroutines-play-services | 1.10.1 | Integração de corrotinas com Play Services |
| JUnit | 4.13.2 | Testes unitários |

O módulo `:solar-engine` é Kotlin/JVM puro. O módulo `:solar-provider` utiliza APIs Android e Wear OS. O módulo `:watchface` permanece declarativo.

---

## Requisitos de desenvolvimento

Ambiente registrado para o projeto:

- Windows 11 ou ambiente compatível com Android Studio;
- Android Studio;
- Android SDK 37;
- Gradle Wrapper incluído no repositório;
- JDK compatível com a configuração do Android Gradle Plugin;
- Dispositivo ou emulador Wear OS para validação;
- Galaxy Watch 6 utilizado nas validações físicas reportadas.

O ambiente anteriormente documentado utiliza daemon JDK 25. A versão efetiva do JDK deve ser conferida com a configuração do Gradle e do Android Gradle Plugin do checkout utilizado.

## Compilação e testes

### Windows PowerShell

Compilar o motor astronômico e executar seus testes:

```powershell
.\gradlew.bat :solar-engine:test
```

Compilar o provedor:

```powershell
.\gradlew.bat :solar-provider:assembleDebug
```

Compilar a watch face:

```powershell
.\gradlew.bat :watchface:assembleDebug
```

Compilar todos os módulos:

```powershell
.\gradlew.bat assembleDebug
```

### Linux/macOS

Os mesmos comandos podem ser executados com `./gradlew`, desde que o wrapper tenha permissão de execução:

```bash
./gradlew :solar-engine:test
./gradlew :solar-provider:assembleDebug
./gradlew :watchface:assembleDebug
./gradlew assembleDebug
```

### Verificação do ambiente

```powershell
java -version
.\gradlew.bat --version
```

Para conferir os dispositivos Android conectados:

```powershell
adb devices -l
```

**Observação:** uma compilação bem-sucedida verifica a construção dos artefatos, mas não comprova, sozinha, o funcionamento da localização, a entrega dos dados da complication ou a correção da renderização na watch face.

## Instalação e validação no relógio

A validação física reportada utilizou um Galaxy Watch 6.

O procedimento geral de validação deve contemplar:

1. Compilar os módulos Android;
2. Instalar os APKs correspondentes;
3. Conceder as permissões de localização solicitadas;
4. Executar o fluxo inicial de obtenção de localização;
5. Disponibilizar/ativar a watch face;
6. Verificar a entrega dos dados da complication;
7. Conferir os horários e a geometria solar;
8. Testar o comportamento quando a localização está indisponível;
9. Verificar a atualização dos dados após deslocamento ou mudança de data.

A instalação dos APKs e a concessão de permissões devem seguir a configuração efetiva dos módulos e do dispositivo. Não se deve assumir que a compilação de um único módulo instala automaticamente os demais.

---

## Estrutura do repositório

Estrutura lógica dos módulos e arquivos relevantes:

```text
Roman24hClock/
├── README.md
├── CHANGELOG.md
├── AGENTS.md
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/
│   └── libs.versions.toml
│
├── solar-engine/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   └── kotlin/
│       │       └── .../
│       │           ├── SolarModels.kt
│       │           ├── SolarCalculator.kt
│       │           └── SolarGeometryMapper.kt
│       └── test/
│           └── kotlin/
│               └── .../
│                   └── SolarCalculatorTest.kt
│
├── solar-provider/
│   ├── build.gradle.kts
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml
│           └── java/
│               └── .../
│                   ├── LocationRepository.kt
│                   ├── PermissionActivity.kt
│                   └── SolarComplicationService.kt
│
├── watchface/
│   ├── build.gradle.kts
│   └── src/
│       └── main/
│           └── res/
│               └── raw/
│                   └── watchface.xml
│
└── docs/
    ├── architecture/
    ├── experiments/
    └── specifications/
```

Os caminhos internos indicados com `...` são abreviações ilustrativas: os pacotes e diretórios exatos devem ser consultados no código-fonte.

---

## Decisões de engenharia

### Separação do motor astronômico

O cálculo foi isolado em uma biblioteca Kotlin/JVM sem dependência de Android. Isso permite testar a lógica matemática sem inicializar componentes do sistema operacional e facilita sua reutilização em outros contextos.

### Localização aproximada

A aplicação não necessita de precisão métrica. A localização aproximada reduz a necessidade de recursos de maior consumo e é compatível com o objetivo de calcular horários solares.

### Estados polares explícitos

Dia polar e noite polar são estados físicos distintos, não erros numéricos. Representá-los explicitamente evita produzir horários artificiais.

### WFF declarativo

A watch face permanece em WFF v1 com `hasCode="false"`. O processamento foi deslocado para o provedor, mantendo a apresentação separada da aquisição e do cálculo.

### Ausência de dados explícita

Quando não há informação válida, o provedor deve retornar um estado de indisponibilidade. Não são utilizadas coordenadas fictícias nem horários inventados como substitutos silenciosos.

---

## Limitações e pontos de atenção

Os itens abaixo devem ser considerados durante a evolução e a validação do projeto.

### Precisão astronômica

O valor de \(-0{,}8333^\circ\) é uma convenção aproximada para nascer e pôr do sol. A refração atmosférica real varia com as condições meteorológicas e a pressão atmosférica. Portanto, o resultado calculado não deve ser interpretado como previsão exata da aparência do horizonte.

### Localização e atualização

O intervalo de duas horas é uma configuração solicitada ao sistema, não uma garantia de execução periódica exata. O Android pode adiar atualizações por políticas de energia e execução em segundo plano.

### Cache de localização

A idade da coordenada utilizada influencia a validade do resultado. É necessário avaliar o comportamento após deslocamentos, perda de conectividade, reinicialização e revogação de permissões.

### Contrato da complication

A codificação dos ângulos em `RANGED_VALUE` precisa ser validada contra os tokens e as expressões efetivamente utilizados no XML. A aceitação do dado pelo Wear OS não garante, por si só, que o arco resultante esteja geometricamente correto.

### Estados polares

A representação visual de `PolarDay` e `PolarNight` precisa ser testada separadamente. O tratamento de um intervalo angular pequeno para evitar `min == max` deve ser verificado para assegurar que não produza um elemento visual residual.

### Testes

Os sete testes reportados cobrem cenários importantes em São Paulo, Oslo e Tromsø, mas não constituem uma validação exaustiva para todas as latitudes, longitudes, datas, fusos horários e transições de calendário.

---

## Próximas etapas

- [ ] Revisar o contrato completo entre `SolarComplicationService` e os tokens do WFF;
- [ ] Validar a normalização angular e a orientação dos arcos em diferentes horários;
- [ ] Testar `PolarDay`, `PolarNight` e `Unavailable` visualmente;
- [ ] Testar deslocamentos geográficos e atualização da localização;
- [ ] Verificar o comportamento após reinicialização do relógio;
- [ ] Verificar revogação e restauração das permissões;
- [ ] Avaliar o intervalo efetivo de atualização no Wear OS;
- [ ] Ampliar os testes astronômicos para outras latitudes e datas;
- [ ] Documentar as tolerâncias e fontes dos valores de referência dos testes;
- [ ] Confirmar a licença e a estratégia de distribuição da fonte tipográfica;
- [ ] Documentar o procedimento completo de instalação e ativação;
- [ ] Adicionar capturas de tela da watch face em funcionamento;
- [ ] Avaliar o comportamento de consumo de energia em uso prolongado.

---

## Referências técnicas

- [Watch Face Format — Android Developers](https://developer.android.com/training/wearables/wff)
- [Wear OS — Android Developers](https://developer.android.com/training/wearables)
- [Complications — Android Developers](https://developer.android.com/training/wearables/watch-faces/complications)
- [Request location permissions — Android Developers](https://developer.android.com/develop/sensors-and-location/location/permissions)
- [Google Play services Location API](https://developers.google.com/android/reference/com/google/android/gms/location/package-summary)
- [NOAA Global Monitoring Laboratory — Solar Calculator](https://gml.noaa.gov/grad/solcalc/)
- [Kotlin Documentation](https://kotlinlang.org/docs/home.html)
- [Gradle Documentation](https://docs.gradle.org/current/userguide/userguide.html)

### Documentação do projeto

Consulte também os documentos mantidos no repositório:

- [Requisitos — ER_R24_001](docs/specifications/ER_R24_001_v0.1.md)
- [Decisão arquitetural — ADR-001](docs/architecture/ADR-001.md)
- [Experimento solar — EXP-SOLAR-001](docs/experiments/EXP-SOLAR-001.md)
- [Histórico de alterações — CHANGELOG](CHANGELOG.md)

Os caminhos acima pressupõem que esses documentos estejam presentes na branch consultada.

---

## Licenciamento e fontes

A licença de distribuição do projeto permanece **pendente de definição** no snapshot documentado. Não se deve presumir que o código, os recursos gráficos e as fontes tipográficas estejam automaticamente cobertos pela mesma licença.

A fonte Times New Roman identificada no desenvolvimento possui metadados associados à Monotype Corporation. A presença de um arquivo de fonte no ambiente local não implica autorização para redistribuí-lo publicamente.

Uma alternativa a ser avaliada é a **Liberation Serif**, distribuída sob a licença SIL Open Font License (OFL). A adoção de qualquer fonte deve incluir a licença e os avisos exigidos pelo respectivo projeto.

Arquivos tipográficos cuja redistribuição não esteja autorizada devem permanecer fora do repositório público e ser tratados como dependências locais.

---

<div align="center">

**Roman 24h Clock — Day/Night**

*Um mostrador de 24 horas orientado pela geometria do Sol.*

Desenvolvimento independente • Wear OS • Kotlin • Watch Face Format

</div>
