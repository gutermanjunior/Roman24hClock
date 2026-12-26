# FEAT-4A — Paletas e Estilos Configuráveis

* **Status:** Proposta aprovada
* **Prioridade:** P2
* **Ciclo alvo:** Ciclo 4 (primeira entrega visual após o núcleo)
* **Módulos impactados:** `:watchface` (`watchface.xml`, `watch_face_info.xml`, `strings.xml`)

## Objetivo

Permitir que o usuário alterne entre paletas temáticas no mostrador usando o seletor nativo **Personalizar** do Wear OS (`<UserStyle>` / `<ColorConfiguration>` em WFF v1), preservando o visual clássico monocromático como padrão e sem abrir edição da fonte solar.

## Paletas Iniciais Aprovadas

| # | Paleta | Disco Diurno | Cunha Noturna | Numerais / Ponteiros | Observação |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | **Clássico Monocromático** | `#868686` | `#000000` | `#FFFFFF` | Padrão (default) |
| 2 | **Ouro Solar / Âmbar** | `#D4AF37` / `#C87D2A` | `#1A0D00` | `#FFF8E7` | Inspirado no Sol |
| 3 | **Azul Crepúsculo / Cobalto** | `#4A6984` / `#2B4C7E` | `#0A1128` | `#E0F2FE` | Tema noturno frio |
| 4 | **Verde Esmeralda / Floresta** | `#3B6E57` | `#0D1F17` | `#E8F5E9` | Verde sóbrio |
| 5 | **Terracota / Deserto** | `#A05A42` | `#1A0A05` | `#FDF2E9` | Cobre / areia |

*(Os valores exatos de contraste serão calibrados em tela AMOLED no Galaxy Watch 6 durante a implementação.)*

## Requisitos e Restrições

1. **Pureza WFF v1:** toda a configuração deve ser declarativa no XML (`<ColorConfiguration>` + `[CONFIGURATION.COLOR_PALETTE]`), mantendo `android:hasCode="false"`.
2. **Independência do slot solar:** habilitar `Editable=true` para cores não pode tornar o slot solar substituível por provedores genéricos (`REN-01`).
3. **Modo Ambient (AOD):** manter baixo OPR (pixels acesos) e alto contraste no AOD independentemente da paleta escolhida.
4. **Ponteiro de segundos:** preservar destaque visual coerente (vermelho ou tom harmonizado) sem perder legibilidade sobre nenhum disco diurno.

## Critérios de Aceite

* A paleta selecionada persiste após reinício do relógio.
* A alteração de paleta não afeta nem reinicia a vinculação com `SolarComplicationService`.
* Capturas comparativas aprovadas em modo ativo e AOD para as 5 paletas no emulador e no Galaxy Watch 6.