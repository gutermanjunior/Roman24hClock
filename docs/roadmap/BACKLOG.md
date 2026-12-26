# Backlog de Evolução — Roman 24h Clock (Ciclo 4)

Fonte viva e versionada das funcionalidades pós-núcleo. O PDF `Roman24hClock_Guia_de_Retomada_v1.0.pdf` permanece como retrato consolidado da auditoria de 25/12/2026; novas propostas entram diretamente aqui sem interromper os Ciclos 0 a 3.

## Índice de Funcionalidades (Ciclo 4)

| ID | Funcionalidade | Status | Prioridade | Especificação |
| :--- | :--- | :--- | :--- | :--- |
| 4A | Paletas e estilos configuráveis | Proposta aprovada | P2 | [FEAT-4A-color-palettes.md](features/FEAT-4A-color-palettes.md) |
| 4B | Segundos, órbita e AOD personalizáveis | Planejado | P2 | *A especificar* |
| 4C | Duração da luz, trânsito e próximo evento | Planejado | P2 | *A especificar* |
| 4D | Crepúsculos e expansão astronômica | Planejado | P3 | *A especificar* |
| 4E | Data, bateria e complicações opcionais | Planejado | P3 | *A especificar* |
| 4F | Modo manual e aplicativo companion | Sob demanda | P3 | *A especificar* |
| 4G | Coordenadas geográficas centrais | Proposta aprovada | P2 | [FEAT-4G-geographic-coordinates.md](features/FEAT-4G-geographic-coordinates.md) |

## Implicações Arquiteturais nos Ciclos Anteriores

| Ciclo | O que considerar para evitar retrabalho |
| :--- | :--- |
| **Ciclo 0** | Registrar e versionar o backlog permanente em `docs/roadmap/`. |
| **Ciclo 1** | Nenhuma alteração necessária no motor astronômico por causa de `4A` ou `4G`. |
| **Ciclo 2** | Garantir que `LocationSnapshot` preserve as coordenadas usadas no cálculo solar sem expô-las em logs (`PRI-01`) e excluindo o cache de backup. |
| **Ciclo 3** | Validar o contrato provedor ↔ WFF mantendo o slot solar blindado (`isCustomizable="FALSE"`), permitindo personalização de estilo (`4A`) e avaliando como transportar coordenadas (`4G`) sem interferir em `TITLE`/`TEXT` de nascer e pôr do Sol. |
| **Ciclo 4** | Implementar e validar uma funcionalidade por vez, cada uma com seu próprio teste de regressão. |

## Itens Adiados (Sem Justificativa Atual)

* Aplicativo dedicado de telefone, servidor externo, monitoramento contínuo de posição e fase lunar — só reabrir se houver justificativa explícita de uso após o encerramento do núcleo.