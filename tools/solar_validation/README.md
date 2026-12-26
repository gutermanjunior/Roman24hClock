# Roman24hClock · Solar Validation 0.3.0

Ferramenta offline para comparar horários solares em São Paulo, UTC−03 fixo. Python 3.10 ou superior, somente biblioteca padrão. Execução desta entrega em Python 3.12.16. O arquivo requirements.txt não exige instalação.

## Uso no PowerShell

Extraia o ZIP em uma pasta separada para conservar a versão anterior. A partir da raiz extraída, execute os comandos desejados.

```powershell
Set-Location .\tools\solar_validation
py -m unittest -v
py .\compare_solar.py --year 2028 --detail summary --json-out .\report_2028.json
py .\run_matrix.py
```

O último comando regenera VALIDATION_REPORT.md e os CSV e JSON de dez anos em results. O log de testes registra a execução desta entrega. Para opções de meses, estações, piores dias e tolerâncias use `py .\compare_solar.py --help`. A opção --tolerances controla as faixas descritivas. Os limites de avaliação propostos permanecem fixos. Uma execução completa pode terminar normalmente com métricas fora dos limites.

**Privacidade** — O código e os JSON contêm as coordenadas originais. Conserve o pacote em ambiente privado. As constantes trigonométricas também dependem do local. Alterar apenas as coordenadas da referência invalida a comparação.

## Modelos e compatibilidade

| Chave | Fase usada |
|---|---|
| wff | Ordinal civil de 1 a 365 ou 366 do XML enviado |
| legacy | v0.2.3 com fases 59, 59,5 e 60 entre 28/02 e 01/03 de ano bissexto |
| continuous | Contagem contínua de dias civis desde 22/03/2026 |
| ref | Equações NOAA/Meeus e busca do cruzamento por bisseção |
| usno | Aproximação independente da posição solar do USNO e iteração do ângulo horário |

**Mudança de API** — Para reproduzir o antigo wff_events use legacy_events. A função wff_events agora representa o XML fornecido. As estatísticas detalhadas, os campos sem prefixo de modelo e a coluna clock_mismatch acompanham wff. O bloco comparison do JSON contém métricas dos quatro cálculos frente a ref. Os CSV guardam minutos civis desde meia-noite e erros assinados de cada série. A diferença de duração é o erro do pôr menos o do nascer. A divergência HH:MM conta cada dia uma vez se qualquer evento diferir após arredondamento de meio minuto para cima.

## Fase contínua

Para Δd dias civis desde a âncora, usamos n = 81 + Δd × 2π / (365,2422 × 0,0172142). A âncora conserva o dia 81 de 2026 do modelo original. A escolha é uma convenção de fase, sem ajuste a efemérides. O fator compensa a frequência arredondada do XML. O argumento anual avança 2π/365,2422 rad por dia, inclusive em 29/02 e 01/01. O calendário gregoriano inclui séculos divisíveis por 400 e exclui os demais séculos. A fase contínua é experimental e só existe em Python nesta entrega.

## Referências e alcance

- [NOAA — Solar Calculator](https://gml.noaa.gov/grad/solcalc/calcdetails.html). O programa calcula a altura solar em passos de cinco minutos e refina os cruzamentos até 0,001 min de tolerância numérica.
- [USNO — Approximate Solar Coordinates](https://aa.usno.navy.mil/faq/sun_approx). Implementação local com ascensão reta, declinação e equação do tempo. Iteração separada para cada evento. O ano 2400 extrapola o intervalo de dois séculos em torno de 2000 indicado pelo USNO.
- [USNO — Rise and Set](https://aa.usno.navy.mil/faq/RST_defs). Horizonte idealizado com distância zenital de 90,833°. UTC aproxima a escala de tempo astronômica.

As referências compartilham hipóteses físicas. O teste mede diferenças entre cálculos, sem observações locais ou consultas online. Não reconstrói horário de verão histórico, mesmo para 1993. Não verifica precisão do renderizador WFF, localização automática, permissões ou estados polares do relógio. A matriz cobre anos selecionados. A verificação de 400 anos abrange calendário e passo de fase.

Veja [o relatório](VALIDATION_REPORT.md) e [a execução dos testes](results/test_log.txt). O XML e o APK permanecem fora deste pacote.
