"""Recreate the frozen v0.3.0 evidence offline."""
from pathlib import Path

import compare_solar as solar

YEARS = (1900, 1993, 2000, 2025, 2026, 2027, 2028, 2029, 2100, 2400)
DEST = Path(__file__).resolve().parent / "results"


def run(year):
    rows, failures = solar.compare_year(year)
    if failures or [r["date"] for r in rows] != [d.isoformat() for d in solar.dates_in_year(year)]:
        raise RuntimeError(f"Ano incompleto {year} {failures[:1]}")
    report = solar.build_report_data(rows, solar.DEFAULT_TOLERANCES_MIN, 10, year, solar.SiteConfig())
    solar.write_csv(rows, DEST / f"solar_comparison_{year}.csv")
    solar.write_json(report, DEST / f"solar_report_{year}.json")
    return report


def render(reports):
    lines = [
        "# Roman24hClock · Validação solar v0.3.0",
        "",
        "## 1. Fase sazonal",
        "",
        "Comparamos o ordinal civil do XML, a interpolação da v0.2.3 e uma fase contínua "
        "com período de 365,2422 dias. Os três usam os mesmos coeficientes solares de São Paulo e UTC−03 fixo.",
        "",
        "## 2. Comparação numérica",
        "",
        "Cada célula de erro contém o maior erro absoluto entre nascer e pôr em todo o ano, "
        "em minutos, frente ao cálculo NOAA/Meeus. A coluna USNO compara duas referências calculadas. "
        "A última coluna conta dias com pelo menos uma diferença após arredondar a fase contínua e a referência ao minuto.",
        "",
        "| Ano | Dias | XML | v0.2.3 | Contínua | USNO | Dias HH:MM diferentes |",
        "|---:|---:|---:|---:|---:|---:|---:|",
    ]
    details = ["| Ano | MAE nascer | MAE pôr | Máx. nascer | Máx. pôr | MAE duração | Limites propostos |",
               "|---:|---:|---:|---:|---:|---:|---|"]
    for report in reports:
        year = report["metadata"]["year"]
        models = report["comparison"]
        maxima = [max(models[m][e]["max_abs_min"] for e in solar.EVENTS[:2]) for m in solar.MODELS]
        a = models["continuous"]
        sr, ss, dl = (a[e] for e in solar.EVENTS)
        lines.append(f"| {year} | {report['metadata']['days']} | " +
                     " | ".join(f"{v:.3f}" for v in maxima) + f" | {a['mismatch_days']} |")
        status = "dentro" if a["within_proposed_limits"] else "fora"
        if year > 2100:
            status += " (exploratório)"
        details.append(f"| {year} | {sr['mae_min']:.3f} | {ss['mae_min']:.3f} | "
                       f"{sr['max_abs_min']:.3f} | {ss['max_abs_min']:.3f} | {dl['mae_min']:.3f} | {status} |")
    lines += ["", "### Fase contínua em minutos", "",
              "Critério proposto por evento e por ano completo, calculado antes do arredondamento. "
              "MAE ≤ 1 min e máximo absoluto ≤ 2 min. A duração é informativa.", "", *details,
              "", "## 3. Regressão e cobertura", "",
              f"Total de {sum(r['metadata']['days'] for r in reports)} datas em {len(reports)} anos selecionados. "
              "O gerador confere a sequência civil inteira de cada ano. A suíte separada verifica o ciclo "
              "gregoriano de 400 anos e a continuidade da fase. O ciclo completo é um teste de calendário.",
              "", "## 4. Decisão da versão", "",
              "Preservar as três séries. A versão congela o comparador e mantém a fase contínua como candidata. "
              "O XML permanece inalterado. A aceitação formal de R4 depende da tolerância acordada e da variante instalada.",
              "", "2400 é um ensaio de extrapolação. As duas referências usam o mesmo horizonte idealizado "
              "e aproximações orbitais relacionadas. A concordância mede consistência numérica. "
              "Condições atmosféricas reais, relevo, horário de verão e renderização no dispositivo ficam fora do ensaio.",
              "", "Métodos e fontes no [README](README.md)."]
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    reports = [run(y) for y in YEARS]
    output = render(reports)
    (DEST.parent / "VALIDATION_REPORT.md").write_text(output, encoding="utf-8")
    print(output)
