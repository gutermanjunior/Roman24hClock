#!/usr/bin/env python3
"""Roman24hClock — Validação anual de efemérides solares (requisito R4).

Compara a aproximação WFF (Watch Face Format) de local fixo com um modelo
astronômico de referência baseado nas equações NOAA/Meeus em horário civil local.

Requisitos e restrições:
    - Python 3.10+, apenas biblioteca padrão (sem rede, Android ou pacotes externos).
    - Faixa de validação suportada: 1900–2400 (inclui extrapolações).
    - Não é uma efeméride genérica para regiões polares ou transições de DST.

Entradas / Saídas:
    - CLI: `--year`, `--output`, `--json-out`, `--detail`, `--tolerances`, `--top`.
    - Saída principal: CSV diário enriquecido + relatório detalhado no terminal
      (e opcionalmente JSON estruturado para auditoria/CI).

Notas de privacidade e manutenção:
    - As coordenadas padrão representam o local fixo do protótipo WFF; evite
      publicar coordenadas residenciais exatas em repositórios abertos.
    - Referência astronômica: https://gml.noaa.gov/grad/solcalc/calcdetails.html
"""

from __future__ import annotations

# ============================================================================
# 1. METADADOS DO MÓDULO E IMPORTS (APENAS BIBLIOTECA PADRÃO)
# ============================================================================
__title__ = "Roman24hClock"
__component__ = "R4 Solar Timing Validator"
__version__ = "0.3.0"
__python_requires__ = ">=3.10"
__license__ = "Proprietary"

import argparse
import csv
import json
import math
from collections import defaultdict
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta, timezone
from pathlib import Path
from statistics import mean, pstdev
from typing import Final, Iterator

# ============================================================================
# 2. CONFIGURAÇÃO DO SÍTIO E CONSTANTES ASTRONÔMICAS
# ============================================================================
# ATENÇÃO: as constantes numéricas dentro de `wff_events()` foram pré-calculadas
# especificamente para esta latitude, longitude, fuso e zênite. Alterar o sítio
# aqui muda apenas o modelo de referência, a menos que o WFF também seja regerado.
DEFAULT_LATITUDE_DEG: Final[float] = -23.584001   # Sul negativo (São Paulo)
DEFAULT_LONGITUDE_DEG: Final[float] = -46.642150  # Leste positivo
DEFAULT_UTC_OFFSET_HOURS: Final[int] = -3         # Horário de Brasília (sem DST)
DEFAULT_ZENITH_DEG: Final[float] = 90.833         # 90° + 34′ de refração + 16′ de semidiâmetro, aproximadamente

SECONDS_PER_DAY: Final[float] = 86_400.0
MINUTES_PER_DAY: Final[int] = 1_440
JULIAN_UNIX_EPOCH: Final[float] = 2_440_587.5     # Dia Juliano em 1970-01-01T00:00:00Z
J2000_EPOCH: Final[float] = 2_451_545.0           # Dia Juliano em 2000-01-01T12:00:00 TT (UTC aproximado no cálculo)
DAYS_PER_JULIAN_CENTURY: Final[float] = 36_525.0
BISECTION_TOL_MIN: Final[float] = 0.001           # ~0,06 s: precisão numérica do solver, não física

DEFAULT_TOLERANCES_MIN: Final[tuple[float, ...]] = (1.0, 2.0, 5.0)
SEASON_ORDER: Final[tuple[str, ...]] = (
    "Verão (DJF)",
    "Outono (MAM)",
    "Inverno (JJA)",
    "Primavera (SON)",
)
MIN_VALIDATION_YEAR: Final[int] = 1900
MAX_VALIDATION_YEAR: Final[int] = 2400


@dataclass(frozen=True)
class SiteConfig:
    """Parâmetros imutáveis de localização e convenção de horizonte."""

    latitude_deg: float = DEFAULT_LATITUDE_DEG
    longitude_deg: float = DEFAULT_LONGITUDE_DEG
    utc_offset_hours: int = DEFAULT_UTC_OFFSET_HOURS
    zenith_deg: float = DEFAULT_ZENITH_DEG

    def __post_init__(self) -> None:
        """Reject invalid site parameters before any astronomical calculation."""
        values = (self.latitude_deg, self.longitude_deg, self.utc_offset_hours, self.zenith_deg)
        try:
            finite = all(type(value) in (int, float) and math.isfinite(value) for value in values)
        except (TypeError, ValueError):
            finite = False
        if not finite:
            raise ValueError("Todos os parâmetros de SiteConfig devem ser numéricos e finitos.")
        if isinstance(self.utc_offset_hours, bool) or not isinstance(self.utc_offset_hours, int):
            raise ValueError("O deslocamento UTC deve ser um número inteiro de horas.")
        if not -90.0 <= self.latitude_deg <= 90.0:
            raise ValueError("Latitude deve estar entre -90° e +90°.")
        if not -180.0 <= self.longitude_deg <= 180.0:
            raise ValueError("Longitude deve estar entre -180° e +180°.")
        if not -14.0 <= self.utc_offset_hours <= 14.0:
            raise ValueError("O deslocamento UTC deve estar entre -14 h e +14 h.")
        if not 0.0 < self.zenith_deg < 180.0:
            raise ValueError("O zênite deve estar estritamente entre 0° e 180°.")

    @property
    def tzinfo(self) -> timezone:
        return timezone(timedelta(hours=self.utc_offset_hours))


# ============================================================================
# 3. MODELO WFF (APROXIMAÇÃO EMBARCADA NO MOSTRADOR)
# ============================================================================
def is_gregorian_leap_year(year: int) -> bool:
    """Aplica integralmente a regra gregoriana dos anos bissextos.

    Um ano é bissexto se for divisível por 4, exceto os anos seculares
    (divisíveis por 100), que só são bissextos quando também divisíveis por 400.
    Exemplos de regressão: 1900 e 2100 não são; 2000 e 2400 são.
    """
    return year % 4 == 0 and (year % 100 != 0 or year % 400 == 0)


def effective_day_of_year(day: date) -> float:
    """Retorna a fase ordinal corrigida pela inserção do dia 29 de fevereiro.

    A expressão WFF original usa uma fase anual baseada em 365 dias. Para
    preservar a fase sazonal do calendário após fevereiro, o dia adicional é
    tratado como inserção intermediária: 29/02 recebe fase 59,5; a partir de
    01/03, subtrai-se um dia do ordinal civil. A regra gregoriana completa
    determina em quais anos essa correção é aplicada.

    Isso corrige o salto de fase causado pelo dia bissexto; não transforma a
    aproximação WFF de 365 dias em uma efeméride de período tropical exato.
    """
    ordinal = float(day.timetuple().tm_yday)
    if not is_gregorian_leap_year(day.year):
        return ordinal
    if day.month == 2 and day.day == 29:
        return ordinal - 0.5
    if day.month > 2:
        return ordinal - 1.0
    return ordinal


TROPICAL_DAYS = 365.2422
ANCHOR = date(2026, 3, 22)
STEP = math.tau / (TROPICAL_DAYS * 0.0172142)


def continuous_day(day: date) -> float:
    """Fase sem reinício anual, na escala da fórmula original."""
    return 81.0 + (day - ANCHOR).days * STEP


def wff_events(day: date) -> tuple[float, float]:
    """XML original, com DAY_OF_YEAR em 1..366."""
    return _events_for_n(day.timetuple().tm_yday)


def legacy_events(day: date) -> tuple[float, float]:
    """Política de interpolação de 29/02 da v0.2.3."""
    return _events_for_n(effective_day_of_year(day))


def continuous_events(day: date) -> tuple[float, float]:
    return _events_for_n(continuous_day(day))


def _events_for_n(n: float) -> tuple[float, float]:
    """Mesma geometria e mesmos coeficientes para os três modelos."""
    # Equação do tempo simplificada (em horas), combinando excentricidade da órbita
    # (período anual) e obliquidade da eclíptica (período semestral: 2 * 0.0172142).
    eqtime = (
        0.1645 * math.sin(0.0344284 * (n - 81))
        - 0.1255 * math.cos(0.0172142 * (n - 81))
        - 0.025 * math.sin(0.0172142 * (n - 81))
    )

    # Seno da declinação solar: 0.39779 ≈ sin(23.44°); o termo interno com (n - 3)
    # corrige a equação do centro a partir do periélio (~3 de janeiro).
    sin_dec = 0.39779 * math.sin(
        0.0172142 * (n - 81) + 0.0334 * math.sin(0.0172142 * (n - 3))
    )

    cos_hour = (
        (-0.0145386 + 0.400093 * sin_dec)
        / (0.916474 * math.sqrt(1.0 - sin_dec**2))
    )

    # Clamping em [-1, 1] evita ValueError no acos por arredondamento numérico.
    half_day = 3.819719 * math.acos(max(-1.0, min(1.0, cos_hour)))
    noon = 12.109477 - eqtime
    return 60.0 * (noon - half_day), 60.0 * (noon + half_day)


# ============================================================================
# 4. MODELO ASTRONÔMICO DE REFERÊNCIA (NOAA / MEEUS)
# ============================================================================
def solar_terms(instant: datetime) -> tuple[float, float]:
    """Retorna (declinação solar aparente em rad, equação do tempo em minutos).

    Implementa as equações de século juliano (J2000) usadas na calculadora solar
    da NOAA (baseadas em Jean Meeus, Astronomical Algorithms). Diferente do WFF,
    avalia a posição do Sol no instante exato (não apenas por dia inteiro `n`),
    capturando o movimento solar entre o nascer e o pôr do mesmo dia.
    """
    jd = instant.timestamp() / SECONDS_PER_DAY + JULIAN_UNIX_EPOCH
    t = (jd - J2000_EPOCH) / DAYS_PER_JULIAN_CENTURY

    # Longitude geométrica média (l0), anomalia média (m) e excentricidade orbital (e)
    l0 = math.radians((280.46646 + t * (36000.76983 + 0.0003032 * t)) % 360.0)
    m = math.radians((357.52911 + t * (35999.05029 - 0.0001537 * t)) % 360.0)
    e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

    # Equação do centro (diferença entre anomalia verdadeira e média, em graus)
    center = (
        math.sin(m) * (1.914602 - t * (0.004817 + 0.000014 * t))
        + math.sin(2.0 * m) * (0.019993 - 0.000101 * t)
        + math.sin(3.0 * m) * 0.000289
    )

    # Correção de nutação e aberração (omega = longitude do nodo ascendente lunar)
    omega = math.radians(125.04 - 1934.136 * t)
    apparent_lon = l0 + math.radians(center - 0.00569 - 0.00478 * math.sin(omega))

    # Obliquidade aparente da eclíptica (inclinação do eixo terrestre corrigida)
    seconds = 21.448 - t * (46.815 + t * (0.00059 - 0.001813 * t))
    obliquity = math.radians(
        23.0 + (26.0 + seconds / 60.0) / 60.0 + 0.00256 * math.cos(omega)
    )
    declination = math.asin(math.sin(obliquity) * math.sin(apparent_lon))

    # Equação do tempo via série de Fourier em função de obliquidade (y) e órbita (e)
    y = math.tan(obliquity / 2.0) ** 2
    eqtime = 4.0 * math.degrees(
        y * math.sin(2.0 * l0)
        - 2.0 * e * math.sin(m)
        + 4.0 * e * y * math.sin(m) * math.cos(2.0 * l0)
        - 0.5 * (y**2) * math.sin(4.0 * l0)
        - 1.25 * (e**2) * math.sin(2.0 * m)
    )
    return declination, eqtime


def reference_events(day: date, site: SiteConfig = SiteConfig()) -> tuple[float, float]:
    """Encontra nascer e pôr do Sol por bissecção na altitude solar contínua.

    Em vez de assumir declinação constante ao longo do dia (como fórmulas fechadas
    simples), buscamos mudanças de sinal ao longo do dia civil e refinamos cada
    cruzamento por bissecção. Isso evita presumir que o meio-dia solar ocorre às
    12:00 e permite identificar explicitamente dias sem dois eventos (por exemplo,
    dia/noite polar). O modelo continua destinado a dias civis sem transição de DST.
    """
    midnight = datetime.combine(day, time.min, site.tzinfo)
    phi = math.radians(site.latitude_deg)
    threshold = math.cos(math.radians(site.zenith_deg))

    def horizon(minutes: float) -> float:
        dec, eqtime = solar_terms(midnight + timedelta(minutes=minutes))
        # Converte hora civil em tempo solar verdadeiro e depois em ângulo horário (ha)
        true_solar = (
            minutes + eqtime + 4.0 * site.longitude_deg - 60.0 * site.utc_offset_hours
        ) % MINUTES_PER_DAY
        ha = math.radians(true_solar / 4.0 - 180.0)
        # Lei dos cossenos esférica: sin(altitude) = sin(φ)sin(δ) + cos(φ)cos(δ)cos(H)
        return (
            math.sin(phi) * math.sin(dec)
            + math.cos(phi) * math.cos(dec) * math.cos(ha)
            - threshold
        )

    def root(a: float, b: float) -> float:
        """Refine one bracketed horizon crossing with bisection."""
        fa, fb = horizon(a), horizon(b)
        if fa * fb > 0.0:
            raise ValueError("Intervalo não contém cruzamento do horizonte.")
        while b - a > BISECTION_TOL_MIN:
            mid = (a + b) / 2.0
            fm = horizon(mid)
            if fm == 0.0:
                return mid
            if fa * fm <= 0.0:
                b, fb = mid, fm
            else:
                a, fa = mid, fm
        return (a + b) / 2.0

    # Do not assume that noon is exactly 12:00 or that each half-day brackets
    # a crossing. Scan the civil day and identify rising/setting sign changes.
    # This also gives an explicit failure for polar day/night instead of a
    # misleading generic bisection error.
    step = 5.0
    samples = [(minute, horizon(minute)) for minute in range(0, 1440, int(step))]
    samples.append((1440.0, horizon(1440.0)))
    crossings: list[tuple[str, float]] = []
    for (a, fa), (b, fb) in zip(samples, samples[1:]):
        # Include a root that lands exactly on a sampling boundary. The previous
        # implementation skipped fa == 0, which could lose a crossing entirely.
        if fa == 0.0:
            before = horizon(a - step / 10.0)
            after = horizon(min(1440.0, a + step / 10.0))
            if before * after < 0.0:
                event = "sunrise" if after > before else "sunset"
                crossings.append((event, a))
            continue
        if fa * fb < 0.0:
            event = "sunrise" if fb > fa else "sunset"
            crossings.append((event, root(a, b)))

    # O intervalo civil exclui 24:00.
    # Remove duplicate detections caused by a root coinciding with a sample
    # boundary, while preserving distinct events.
    unique_crossings: list[tuple[str, float]] = []
    for event, minute in crossings:
        if not any(kind == event and abs(existing - minute) < 0.01
                   for kind, existing in unique_crossings):
            unique_crossings.append((event, minute))

    sunrises = [minute for event, minute in unique_crossings if event == "sunrise"]
    sunsets = [minute for event, minute in unique_crossings if event == "sunset"]
    if len(sunrises) != 1 or len(sunsets) != 1:
        maximum = max(value for _, value in samples)
        minimum = min(value for _, value in samples)
        # These labels describe the sampled civil day, not a rigorous global
        # polar-region classification or a complete ephemeris determination.
        if minimum > 1e-8:
            state = "Sol acima do horizonte em todas as amostras do dia (condição compatível com dia polar)."
        elif maximum < -1e-8:
            state = "Sol abaixo do horizonte em todas as amostras do dia (condição compatível com noite polar)."
        else:
            state = "Não foi possível identificar exatamente um nascer e um pôr do Sol no dia civil."
        raise ValueError(f"{day}: {state} Cruzamentos encontrados: nascer={len(sunrises)}, pôr={len(sunsets)}.")

    return sunrises[0], sunsets[0]



# ============================================================================
# 5. UTILITÁRIOS DE CALENDÁRIO, FORMATAÇÃO E ESTATÍSTICA
# ============================================================================
def dates_in_year(year: int) -> Iterator[date]:
    """Gera todas as datas civis do ano (365 ou 366 em anos bissextos)."""
    day = date(year, 1, 1)
    while day.year == year:
        yield day
        day += timedelta(days=1)


def clock(minutes: float) -> str:
    """Arredonda para o minuto mais próximo (half-up), espelhando o texto do WFF.

    Nota: usa `floor(x + 0.5)` em vez de `round()` porque o `round()` do Python
    faz *banker's rounding* (empates vão para o par), enquanto relógios digitais
    normalmente arredondam `.5` para cima.
    """
    total = math.floor(minutes + 0.5) % MINUTES_PER_DAY
    return f"{total // 60:02d}:{total % 60:02d}"


def season_label(day: date) -> str:
    """Classifica a data na estação meteorológica do Hemisfério Sul."""
    month = day.month
    if month in (12, 1, 2):
        return "Verão (DJF)"
    if month in (3, 4, 5):
        return "Outono (MAM)"
    if month in (6, 7, 8):
        return "Inverno (JJA)"
    return "Primavera (SON)"


def percentile(values: list[float], q: float) -> float:
    """Calcula percentil `q` (0–100) com interpolação linear, sem numpy."""
    if not values:
        return float("nan")
    ordered = sorted(values)
    if len(ordered) == 1:
        return ordered[0]
    pos = (len(ordered) - 1) * (q / 100.0)
    lo = math.floor(pos)
    hi = math.ceil(pos)
    if lo == hi:
        return ordered[lo]
    return ordered[lo] + (ordered[hi] - ordered[lo]) * (pos - lo)


# ============================================================================
# 6. EXECUÇÃO ANUAL E ENRIQUECIMENTO DE MÉTRICAS DIÁRIAS
# ============================================================================
def usno_events(day: date, site: SiteConfig = SiteConfig()) -> tuple[float, float]:
    """Verificação independente por ponto fixo para o local do protótipo.

    https://aa.usno.navy.mil/faq/sun_approx
    """
    phi = math.radians(site.latitude_deg)
    noon = 720 - 4 * site.longitude_deg + 60 * site.utc_offset_hours

    def solve(sign):
        minute = noon + sign * 360
        for _ in range(15):
            d = (day - date(2000, 1, 1)).days + (minute - 60 * site.utc_offset_hours - 720) / 1440
            g = math.radians(357.529 + 0.98560028 * d)
            q = 280.459 + 0.98564736 * d
            lon = math.radians(q + 1.915 * math.sin(g) + 0.020 * math.sin(2 * g))
            eps = math.radians(23.439 - 0.00000036 * d)
            ra = math.degrees(math.atan2(math.cos(eps) * math.sin(lon), math.cos(lon)))
            dec = math.asin(math.sin(eps) * math.sin(lon))
            eot = 4 * ((q - ra + 180) % 360 - 180)
            x = ((math.cos(math.radians(site.zenith_deg)) - math.sin(phi) * math.sin(dec))
                 / (math.cos(phi) * math.cos(dec)))
            if abs(x) > 1:
                raise ValueError("Sem cruzamento no modelo USNO.")
            new = noon - eot + sign * 4 * math.degrees(math.acos(x))
            if abs(new - minute) < 1e-7 and 0 <= new < 1440:
                return new
            minute = new
        raise ValueError("USNO sem convergência no dia civil.")

    return solve(-1), solve(1)


MODELS = ("wff", "legacy", "continuous", "usno")
EVENTS = ("sunrise", "sunset", "daylight")


def compare_models(rows, year):
    """Usa tempos contínuos antes do arredondamento para exibição."""
    complete = [r["date"] for r in rows] == [d.isoformat() for d in dates_in_year(year)]
    result = {}
    for model in MODELS:
        metrics = {}
        for event in EVENTS:
            errors = [r[f"{model}_{event}_min"] - r[f"ref_{event}_min"] for r in rows]
            summary = metric_summary(errors)
            summary["worst_date"] = rows[max(range(len(rows)), key=lambda i: abs(errors[i]))]["date"]
            metrics[event] = summary
        metrics["mismatch_days"] = sum(
            any(r[f"{model}_{e}"] != r[f"ref_{e}"] for e in EVENTS[:2]) for r in rows
        )
        if model != "usno":
            metrics["within_proposed_limits"] = complete and all(
                metrics[e]["mae_min"] <= 1 and metrics[e]["max_abs_min"] <= 2
                for e in EVENTS[:2]
            )
        result[model] = metrics
    return result


def compare_year(
    year: int,
    site: SiteConfig = SiteConfig(),
) -> tuple[list[dict], list[tuple[str, str]]]:
    """Executa a comparação diária entre WFF e referência para um ano inteiro.

    Retorna `(rows, failed_days)` para que uma falha isolada de solver não
    interrompa silenciosamente o restante do relatório anual.
    """
    if not MIN_VALIDATION_YEAR <= year <= MAX_VALIDATION_YEAR:
        raise ValueError(
            f"Faixa de validação suportada: {MIN_VALIDATION_YEAR}–{MAX_VALIDATION_YEAR}."
        )
    if site != SiteConfig():
        raise ValueError("Os coeficientes WFF exigem o local e fuso originais.")
    rows: list[dict] = []
    failed_days: list[tuple[str, str]] = []

    for day in dates_in_year(year):
        try:
            wr, ws = wff_events(day)
            rr, rs = reference_events(day, site)
            extra = {"continuous_phase": continuous_day(day), "legacy_phase": effective_day_of_year(day)}
            for name, fn in (("legacy", legacy_events), ("continuous", continuous_events), ("usno", usno_events)):
                rise, setting = fn(day)
                for event, value, ref in zip(EVENTS, (rise, setting, setting-rise), (rr, rs, rs-rr)):
                    extra[f"{name}_{event}_min"] = value
                    extra[f"{name}_{event}_error_min"] = value - ref
                    if event != "daylight":
                        extra[f"{name}_{event}"] = clock(value)
        except ValueError as exc:
            failed_days.append((day.isoformat(), str(exc)))
            continue

        w_daylight = ws - wr
        r_daylight = rs - rr
        sr_err = wr - rr
        ss_err = ws - rs
        dl_err = w_daylight - r_daylight

        w_sr_txt, r_sr_txt = clock(wr), clock(rr)
        w_ss_txt, r_ss_txt = clock(ws), clock(rs)

        # Mesmo erros sub-minuto (ex.: 05:29.48 vs 05:29.52) podem mudar o minuto
        # exibido na tela do relógio; rastrear isso mede o impacto visual real.
        clock_mismatch = int((w_sr_txt != r_sr_txt) or (w_ss_txt != r_ss_txt))

        rows.append({
            "date": day.isoformat(),
            **extra,
            "day_of_year": day.timetuple().tm_yday,
            "season": season_label(day),
            "wff_sunrise": w_sr_txt,
            "ref_sunrise": r_sr_txt,
            "wff_sunset": w_ss_txt,
            "ref_sunset": r_ss_txt,
            "clock_mismatch": clock_mismatch,
            "wff_sunrise_min": wr,
            "ref_sunrise_min": rr,
            "wff_sunset_min": ws,
            "ref_sunset_min": rs,
            "wff_daylight_min": w_daylight,
            "ref_daylight_min": r_daylight,
            "sunrise_error_min": sr_err,
            "sunset_error_min": ss_err,
            "daylight_error_min": dl_err,
            "sunrise_error_sec": sr_err * 60.0,
            "sunset_error_sec": ss_err * 60.0,
            "daylight_error_sec": dl_err * 60.0,
            "abs_sunrise_min": abs(sr_err),
            "abs_sunset_min": abs(ss_err),
            "abs_daylight_min": abs(dl_err),
        })

    return rows, failed_days


# ============================================================================
# 7. AGREGAÇÃO ESTATÍSTICA (ANUAL, MENSAL, SAZONAL, EXTREMOS E MARCOS)
# ============================================================================
def metric_summary(errors: list[float]) -> dict[str, float]:
    """Resume a distribuição de erros assinados e absolutos (em minutos)."""
    if not errors:
        raise ValueError("Não é possível resumir uma série de erros vazia.")
    if not all(math.isfinite(value) for value in errors):
        raise ValueError("A série de erros contém valores não finitos.")
    abs_err = [abs(x) for x in errors]
    return {
        "bias_min": mean(errors),
        "std_min": pstdev(errors) if len(errors) > 1 else 0.0,
        "mae_min": mean(abs_err),
        "rmse_min": math.sqrt(mean(x * x for x in errors)),
        "p50_abs_min": percentile(abs_err, 50.0),
        "p90_abs_min": percentile(abs_err, 90.0),
        "p95_abs_min": percentile(abs_err, 95.0),
        "p99_abs_min": percentile(abs_err, 99.0),
        "min_signed_min": min(errors),
        "max_signed_min": max(errors),
        "max_abs_min": max(abs_err),
    }


def _group_metrics(group: list[dict]) -> dict[str, float | int]:
    """Calcula métricas resumidas para um subconjunto de dias (mês ou estação)."""
    return {
        "days": len(group),
        "sunrise_mae": mean(r["abs_sunrise_min"] for r in group),
        "sunset_mae": mean(r["abs_sunset_min"] for r in group),
        "daylight_mae": mean(r["abs_daylight_min"] for r in group),
        "sunrise_bias": mean(r["sunrise_error_min"] for r in group),
        "sunset_bias": mean(r["sunset_error_min"] for r in group),
        "max_abs_event_min": max(
            max(r["abs_sunrise_min"], r["abs_sunset_min"]) for r in group
        ),
        "clock_mismatch_days": sum(r["clock_mismatch"] for r in group),
    }


def build_report_data(
    rows: list[dict],
    tolerances: tuple[float, ...],
    top_n: int,
    year: int,
    site: SiteConfig,
) -> dict:
    """Consolida todas as visões analíticas em um dicionário serializável em JSON."""
    total = len(rows)
    if total == 0:
        raise ValueError("Nenhuma linha válida para gerar o relatório.")
    if top_n < 1:
        raise ValueError("top_n deve ser pelo menos 1.")
    if not tolerances or any(not math.isfinite(t) or t <= 0.0 for t in tolerances):
        raise ValueError("As tolerâncias devem ser uma sequência não vazia de valores finitos maiores que zero.")

    # 7.1 Resumo anual por evento
    overall: dict[str, dict] = {}
    for event in ("sunrise", "sunset", "daylight"):
        key = f"{event}_error_min"
        errors = [r[key] for r in rows]
        stats = metric_summary(errors)
        worst = max(rows, key=lambda r: abs(r[key]))
        stats["worst_date"] = worst["date"]
        stats["worst_signed_min"] = worst[key]
        overall[event] = stats

    # 7.2 Aderência a limiares de tolerância (R4)
    tolerance_compliance: dict[str, dict[str, float]] = {}
    for tol in sorted(set(tolerances)):
        sr_ok = sum(r["abs_sunrise_min"] <= tol for r in rows) / total * 100.0
        ss_ok = sum(r["abs_sunset_min"] <= tol for r in rows) / total * 100.0
        both_ok = (
            sum(max(r["abs_sunrise_min"], r["abs_sunset_min"]) <= tol for r in rows)
            / total
            * 100.0
        )
        tolerance_compliance[f"{tol:.2f}"] = {
            "threshold_min": tol,
            "sunrise_pct": sr_ok,
            "sunset_pct": ss_ok,
            "both_events_pct": both_ok,
        }

    # 7.3 Divergência no mostrador arredondado (HH:MM)
    sr_mismatch = sum(r["wff_sunrise"] != r["ref_sunrise"] for r in rows)
    ss_mismatch = sum(r["wff_sunset"] != r["ref_sunset"] for r in rows)
    any_mismatch = sum(r["clock_mismatch"] for r in rows)

    # 7.4 Quebra mensal e sazonal
    by_month: dict[str, dict] = {}
    for month in range(1, 13):
        subset = [r for r in rows if int(r["date"][5:7]) == month]
        if subset:
            by_month[f"{month:02d}"] = _group_metrics(subset)

    grouped_season: dict[str, list[dict]] = defaultdict(list)
    for r in rows:
        grouped_season[r["season"]].append(r)
    by_season = {
        name: _group_metrics(grouped_season[name])
        for name in SEASON_ORDER
        if name in grouped_season
    }

    # 7.5 Top-N piores dias (pelo maior erro absoluto entre nascer e pôr)
    worst_days = sorted(
        rows,
        key=lambda r: max(r["abs_sunrise_min"], r["abs_sunset_min"]),
        reverse=True,
    )[:top_n]

    # 7.6 Pontos de checagem astronômicos aproximados (equinócios, solstícios e periélio)
    by_date = {r["date"]: r for r in rows}
    milestone_specs = (
        ("Periélio (~)", f"{year}-01-03"),
        ("Equinócio Mar (~)", f"{year}-03-20"),
        ("Solstício Jun (~)", f"{year}-06-21"),
        ("Afélio (~)", f"{year}-07-04"),
        ("Equinócio Set (~)", f"{year}-09-22"),
        ("Solstício Dez (~)", f"{year}-12-21"),
    )
    milestones = [
        {
            "label": label,
            "date": iso,
            "sr_err_min": by_date[iso]["sunrise_error_min"],
            "ss_err_min": by_date[iso]["sunset_error_min"],
            "dl_err_min": by_date[iso]["daylight_error_min"],
        }
        for label, iso in milestone_specs
        if iso in by_date
    ]

    return {
        "comparison": compare_models(rows, year),
        "metadata": {
            "detailed_model": "wff",
            "reference": "NOAA/Meeus",
            "proposed_limits_min": {"mae": 1, "max_abs": 2},
            "phase_anchor": ANCHOR.isoformat(),
            "period_days": TROPICAL_DAYS,
            "title": __title__,
            "component": __component__,
            "version": __version__,
            "year": year,
            "days": total,
            "site": {
                "latitude_deg": site.latitude_deg,
                "longitude_deg": site.longitude_deg,
                "utc_offset_hours": site.utc_offset_hours,
                "zenith_deg": site.zenith_deg,
            },
        },
        "overall": overall,
        "clock_mismatch": {
            "any_event_days": any_mismatch,
            "any_event_pct": any_mismatch / total * 100.0,
            "sunrise_days": sr_mismatch,
            "sunset_days": ss_mismatch,
        },
        "tolerances_min": tolerance_compliance,
        "by_month": by_month,
        "by_season": by_season,
        "worst_days": [
            {
                "date": r["date"],
                "doy": r["day_of_year"],
                "sr_err_min": r["sunrise_error_min"],
                "ss_err_min": r["sunset_error_min"],
                "dl_err_min": r["daylight_error_min"],
                "wff_sr": r["wff_sunrise"],
                "ref_sr": r["ref_sunrise"],
                "wff_ss": r["wff_sunset"],
                "ref_ss": r["ref_sunset"],
            }
            for r in worst_days
        ],
        "milestones": milestones,
    }


# ============================================================================
# 8. EXPORTAÇÃO (CSV / JSON) E RELATÓRIO EM TERMINAL
# ============================================================================
def write_csv(rows: list[dict], path: Path) -> None:
    """Exporta a série diária completa preservando 6 casas decimais nos floats."""
    if not rows:
        raise ValueError("Não é possível exportar CSV sem linhas de dados.")
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as fp:
        writer = csv.DictWriter(fp, fieldnames=list(rows[0]))
        writer.writeheader()
        for row in rows:
            writer.writerow({
                key: f"{value:.6f}" if isinstance(value, float) else value
                for key, value in row.items()
            })


def write_json(report_data: dict, path: Path) -> None:
    """Exporta o resumo estatístico estruturado para auditoria ou CI."""
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8") as fp:
        json.dump(report_data, fp, indent=2, ensure_ascii=False)


def print_report(
    report_data: dict,
    detail: str,
    failed_days: list[tuple[str, str]],
) -> None:
    """Imprime o relatório formatado conforme o nível de detalhe escolhido."""
    print("Model        MAE rise/set    Max rise/set   HH:MM days   Proposed limits")
    for name, data in report_data["comparison"].items():
        a, b = data["sunrise"], data["sunset"]
        print(f"{name:11} {a['mae_min']:6.3f}/{b['mae_min']:.3f}    "
              f"{a['max_abs_min']:6.3f}/{b['max_abs_min']:.3f}     "
              f"{data['mismatch_days']:4}        {data.get('within_proposed_limits', '-')}")
    print("Minutes vs NOAA/Meeus. Proposed MAE <= 1 and max <= 2 per event. Details for XML only.")
    meta = report_data["metadata"]
    print(
        f"{meta['title']} ({meta['year']}) | Days: {meta['days']} | "
        "Convention: WFF - reference (minutes)"
    )
    print("-" * 88)
    print("Event      Bias     Std     MAE    RMSE     p50     p95     p99   MaxAbs (Date)")
    for event in ("sunrise", "sunset", "daylight"):
        s = report_data["overall"][event]
        print(
            f"{event:8} "
            f"{s['bias_min']:+7.3f} {s['std_min']:7.3f} "
            f"{s['mae_min']:7.3f} {s['rmse_min']:7.3f} "
            f"{s['p50_abs_min']:7.3f} {s['p95_abs_min']:7.3f} {s['p99_abs_min']:7.3f} "
            f"{s['max_abs_min']:7.3f}  ({s['worst_date']})"
        )

    cm = report_data["clock_mismatch"]
    print(
        f"\nClock HH:MM mismatch: {cm['any_event_days']}/{meta['days']} days "
        f"({cm['any_event_pct']:.1f}%) | sunrise={cm['sunrise_days']} sunset={cm['sunset_days']}"
    )

    print("\nTolerance compliance (% of days within |error| limit):")
    for entry in report_data["tolerances_min"].values():
        print(
            f"  <= {entry['threshold_min']:4.1f} min : "
            f"sunrise={entry['sunrise_pct']:5.1f}%  "
            f"sunset={entry['sunset_pct']:5.1f}%  "
            f"both={entry['both_events_pct']:5.1f}%"
        )

    if detail in ("months", "all"):
        print("\nMonth  Days  SR_MAE  SS_MAE  DL_MAE  SR_Bias  SS_Bias  MaxAbs  Mismatch")
        for month, vals in report_data["by_month"].items():
            print(
                f"{month}     {vals['days']:4d}  "
                f"{vals['sunrise_mae']:6.3f}  {vals['sunset_mae']:6.3f}  {vals['daylight_mae']:6.3f}  "
                f"{vals['sunrise_bias']:+7.3f}  {vals['sunset_bias']:+7.3f}  "
                f"{vals['max_abs_event_min']:6.3f}  {vals['clock_mismatch_days']:8d}"
            )

    if detail in ("seasons", "all"):
        print("\nSeason          Days  SR_MAE  SS_MAE  DL_MAE  SR_Bias  SS_Bias  MaxAbs  Mismatch")
        for season, vals in report_data["by_season"].items():
            print(
                f"{season:15} {vals['days']:4d}  "
                f"{vals['sunrise_mae']:6.3f}  {vals['sunset_mae']:6.3f}  {vals['daylight_mae']:6.3f}  "
                f"{vals['sunrise_bias']:+7.3f}  {vals['sunset_bias']:+7.3f}  "
                f"{vals['max_abs_event_min']:6.3f}  {vals['clock_mismatch_days']:8d}"
            )

    if detail in ("worst", "all"):
        print(f"\nTop {len(report_data['worst_days'])} worst days (ranked by max(|SR|, |SS|)):")
        for r in report_data["worst_days"]:
            print(
                f"  {r['date']} (doy {r['doy']:3d})  "
                f"SR={r['sr_err_min']:+6.2f}m ({r['wff_sr']}/{r['ref_sr']})  "
                f"SS={r['ss_err_min']:+6.2f}m ({r['wff_ss']}/{r['ref_ss']})  "
                f"DL={r['dl_err_min']:+6.2f}m"
            )

    if detail in ("seasons", "worst", "all") and report_data["milestones"]:
        print("\nAstronomical checkpoints (approximate dates):")
        for m in report_data["milestones"]:
            print(
                f"  {m['label']:18} {m['date']}  "
                f"SR={m['sr_err_min']:+6.2f}m  SS={m['ss_err_min']:+6.2f}m  DL={m['dl_err_min']:+6.2f}m"
            )

    if failed_days:
        print(f"\nWARNING: {len(failed_days)} day(s) failed reference solver:")
        for iso, reason in failed_days:
            print(f"  {iso}: {reason}")

    print("\nNote: R4 limits are provisional. Years beyond 2100 are exploratory.")


# ============================================================================
# 9. INTERFACE DE LINHA DE COMANDO (CLI) E PONTO DE ENTRADA
# ============================================================================
def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Validação anual WFF vs NOAA/Meeus para o Roman24hClock (R4)."
    )
    parser.add_argument(
        "--year",
        type=int,
        default=datetime.now(SiteConfig().tzinfo).year,
        help=f"Ano a validar ({MIN_VALIDATION_YEAR}–{MAX_VALIDATION_YEAR}).",
    )
    parser.add_argument(
        "--output",
        type=Path,
        help="Caminho do CSV diário (padrão: solar_comparison_<year>.csv).",
    )
    parser.add_argument(
        "--json-out",
        type=Path,
        help="Caminho opcional para exportar o resumo estatístico em JSON.",
    )
    parser.add_argument(
        "--detail",
        choices=("summary", "months", "seasons", "worst", "all"),
        default="all",
        help="Nível de detalhamento exibido no terminal (padrão: all).",
    )
    parser.add_argument(
        "--tolerances",
        type=float,
        nargs="+",
        default=list(DEFAULT_TOLERANCES_MIN),
        help="Limiares de tolerância em minutos para o relatório R4 (padrão: 1 2 5).",
    )
    parser.add_argument(
        "--top",
        type=int,
        default=10,
        help="Quantidade de piores dias listados no ranking (padrão: 10).",
    )
    args = parser.parse_args()

    if not MIN_VALIDATION_YEAR <= args.year <= MAX_VALIDATION_YEAR:
        parser.error(f"Faixa de validação suportada: {MIN_VALIDATION_YEAR}–{MAX_VALIDATION_YEAR}")
    if any(not math.isfinite(t) or t <= 0 for t in args.tolerances):
        parser.error("Todas as tolerâncias devem ser finitas e maiores que zero.")
    if args.top < 1:
        parser.error("--top deve ser pelo menos 1.")
    return args


def main() -> None:
    args = parse_args()
    site = SiteConfig()

    rows, failed_days = compare_year(args.year, site)
    if failed_days:
        raise SystemExit(f"Ano incompleto ({len(failed_days)} falhas). Primeira falha {failed_days[0]}")
    report_data = build_report_data(
        rows=rows,
        tolerances=tuple(args.tolerances),
        top_n=args.top,
        year=args.year,
        site=site,
    )

    csv_path = args.output or Path(f"solar_comparison_{args.year}.csv")
    write_csv(rows, csv_path)
    if args.json_out:
        write_json(report_data, args.json_out)

    print_report(report_data, detail=args.detail, failed_days=failed_days)
    print(f"\nCSV : {csv_path.resolve()}")
    if args.json_out:
        print(f"JSON: {args.json_out.resolve()}")


if __name__ == "__main__":
    main()
