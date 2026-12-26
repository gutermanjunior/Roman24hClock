# Roman24hClock · Validação solar v0.3.0

## 1. Fase sazonal

Comparamos o ordinal civil do XML, a interpolação da v0.2.3 e uma fase contínua com período de 365,2422 dias. Os três usam os mesmos coeficientes solares de São Paulo e UTC−03 fixo.

## 2. Comparação numérica

Cada célula de erro contém o maior erro absoluto entre nascer e pôr em todo o ano, em minutos, frente ao cálculo NOAA/Meeus. A coluna USNO compara duas referências calculadas. A última coluna conta dias com pelo menos uma diferença após arredondar a fase contínua e a referência ao minuto.

| Ano | Dias | XML | v0.2.3 | Contínua | USNO | Dias HH:MM diferentes |
|---:|---:|---:|---:|---:|---:|---:|
| 1900 | 365 | 1.502 | 1.502 | 1.076 | 0.061 | 199 |
| 1993 | 365 | 1.148 | 1.148 | 1.148 | 0.050 | 212 |
| 2000 | 366 | 1.767 | 1.441 | 1.148 | 0.048 | 220 |
| 2025 | 365 | 1.410 | 1.410 | 1.171 | 0.051 | 235 |
| 2026 | 365 | 1.180 | 1.180 | 1.173 | 0.050 | 224 |
| 2027 | 365 | 1.302 | 1.302 | 1.175 | 0.050 | 241 |
| 2028 | 366 | 1.549 | 1.679 | 1.177 | 0.049 | 238 |
| 2029 | 365 | 1.448 | 1.448 | 1.179 | 0.047 | 238 |
| 2100 | 365 | 1.322 | 1.322 | 1.241 | 0.052 | 276 |
| 2400 | 366 | 1.859 | 1.976 | 1.635 | 0.115 | 330 |

### Fase contínua em minutos

Critério proposto por evento e por ano completo, calculado antes do arredondamento. MAE ≤ 1 min e máximo absoluto ≤ 2 min. A duração é informativa.

| Ano | MAE nascer | MAE pôr | Máx. nascer | Máx. pôr | MAE duração | Limites propostos |
|---:|---:|---:|---:|---:|---:|---|
| 1900 | 0.336 | 0.407 | 0.888 | 1.076 | 0.162 | dentro |
| 1993 | 0.399 | 0.473 | 0.917 | 1.148 | 0.159 | dentro |
| 2000 | 0.408 | 0.476 | 0.925 | 1.148 | 0.152 | dentro |
| 2025 | 0.441 | 0.505 | 0.929 | 1.171 | 0.157 | dentro |
| 2026 | 0.441 | 0.507 | 0.928 | 1.173 | 0.158 | dentro |
| 2027 | 0.442 | 0.508 | 0.927 | 1.175 | 0.159 | dentro |
| 2028 | 0.441 | 0.509 | 0.928 | 1.177 | 0.159 | dentro |
| 2029 | 0.442 | 0.512 | 0.929 | 1.179 | 0.159 | dentro |
| 2100 | 0.535 | 0.610 | 0.957 | 1.241 | 0.157 | dentro |
| 2400 | 0.926 | 1.074 | 1.402 | 1.635 | 0.182 | fora (exploratório) |

## 3. Regressão e cobertura

Total de 3653 datas em 10 anos selecionados. O gerador confere a sequência civil inteira de cada ano. A suíte separada verifica o ciclo gregoriano de 400 anos e a continuidade da fase. O ciclo completo é um teste de calendário.

## 4. Decisão da versão

Preservar as três séries. A versão congela o comparador e mantém a fase contínua como candidata. O XML permanece inalterado. A aceitação formal de R4 depende da tolerância acordada e da variante instalada.

2400 é um ensaio de extrapolação. As duas referências usam o mesmo horizonte idealizado e aproximações orbitais relacionadas. A concordância mede consistência numérica. Condições atmosféricas reais, relevo, horário de verão e renderização no dispositivo ficam fora do ensaio.

Métodos e fontes no [README](README.md).
