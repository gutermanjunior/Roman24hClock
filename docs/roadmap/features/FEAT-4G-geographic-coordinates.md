# FEAT-4G — Coordenadas Geográficas Centrais

* **Status:** Proposta aprovada
* **Prioridade:** P2
* **Ciclo alvo:** Ciclo 4
* **Módulos impactados:** `:solar-provider`, `:watchface` (e eventualmente `:solar-engine` para formatação pura)

## Objetivo

Exibir as coordenadas geográficas aproximadas do usuário de forma minimalista no centro do disco solar, evocando um instrumento náutico/astronômico sem poluir o mostrador nem adicionar consumo energético.

## Especificação Visual e de Formato

* **Formato:** graus e minutos de arco (sem segundos decimais):

  ```text
  23° 35′ S
  46° 38′ W
  ```

* **Posicionamento:** centralizado dentro do disco solar (`X=225`), com **latitude acima** e **longitude abaixo** do eixo central.
* **Tipografia:** sans-serif limpa e discreta (`SYNC_TO_DEVICE` / mesma família da hora digital — **não** usar Times New Roman).
* **Hierarquia visual:** tamanho e contraste sutis para não competir com os 24 numerais romanos, horários solares ou ponteiros.

## Requisitos de Privacidade e Energia

1. **Exibição opcional (opt-in):** deve poder ser ligada/desligada pelo usuário; não exibir coordenadas quando a permissão estiver negada ou o cache vencido (`LOC-01` / `PRI-01`).
2. **Zero consumo adicional:** reutilizar estritamente as coordenadas já presentes no `LocationSnapshot` usado pelo cálculo solar — nunca disparar novas aquisições de localização apenas para exibição.
3. **Privacidade em logs e backup:** nunca registrar coordenadas brutas em `Log.d`/`Log.w` nem incluí-las em backup na nuvem.

## Decisões Técnicas Pendentes para o Ciclo 3 / Início do Ciclo 4

* **Transporte provedor → WFF:** `RANGED_VALUE` já usa `min`/`max` para o arco noturno e `TITLE`/`TEXT` para nascer e pôr do Sol. Avaliar no Ciclo 3 a alternativa mais limpa em WFF v1:
  * **Opção A:** segundo slot dedicado (`SHORT_TEXT` ou `LONG_TEXT`, `isCustomizable="FALSE"`) fornecido por serviço irmão/estendido no `:solar-provider`.
  * **Opção B:** renderização minimalista via `MonochromaticImage` no próprio `RANGED_VALUE` (exige validar nitidez, memória e adaptação às paletas da `FEAT-4A`).

* **Oclusão e contraste:** testar a posição vertical exata sob os ponteiros esqueletizados, o relógio digital orbitando e sobre todas as paletas da `FEAT-4A` (incluindo fundo preto da cunha noturna e disco diurno colorido).

## Critérios de Aceite

* Coordenadas exibidas coincidem com o `LocationSnapshot` ativo, formatadas corretamente para os quatro hemisférios (`N`/`S`, `E`/`W`).
* Em estados `Unavailable` ou com o toggle desligado, nada é exibido no centro do disco.
* Nenhuma requisição adicional ao `FusedLocationProviderClient` é gerada pela ativação da feature.