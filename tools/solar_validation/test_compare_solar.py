"""Regression and sanity tests; run with: python -m unittest -v."""
import csv
import math
import tempfile
import unittest
from datetime import date
from pathlib import Path

from compare_solar import (
    SiteConfig, clock, compare_year, dates_in_year, reference_events,
    wff_events, write_csv, metric_summary, build_report_data,
    is_gregorian_leap_year, effective_day_of_year,
)


class SolarTests(unittest.TestCase):
    def test_wff_regression(self):
        rise, setting = wff_events(date(2026, 12, 25))
        self.assertAlmostEqual(rise / 60, 5.325001903545097, places=8)
        self.assertAlmostEqual(setting / 60, 18.910399070964083, places=8)

    def test_complete_gregorian_leap_year_rule(self):
        cases = {
            1900: False, 1993: False, 1996: True, 2000: True,
            2026: False, 2028: True, 2100: False, 2400: True,
        }
        for year, expected in cases.items():
            with self.subTest(year=year):
                self.assertEqual(is_gregorian_leap_year(year), expected)
                self.assertEqual(len(list(dates_in_year(year))), 366 if expected else 365)

    def test_leap_day_is_inserted_without_march_phase_jump(self):
        self.assertEqual(effective_day_of_year(date(2028, 2, 28)), 59.0)
        self.assertEqual(effective_day_of_year(date(2028, 2, 29)), 59.5)
        self.assertEqual(effective_day_of_year(date(2028, 3, 1)), 60.0)
        # The same civil date has the same WFF seasonal phase in leap/non-leap years.
        self.assertEqual(effective_day_of_year(date(2028, 3, 1)),
                         effective_day_of_year(date(2027, 3, 1)))

    def test_leap_century_phase_policy(self):
        # 2100 is secular but not leap: no phase correction after February.
        self.assertEqual(effective_day_of_year(date(2100, 3, 1)), 60.0)
        # 2400 is divisible by 400: the leap-day correction is applied.
        self.assertEqual(effective_day_of_year(date(2400, 3, 1)), 60.0)
        self.assertEqual(effective_day_of_year(date(2400, 2, 29)), 59.5)

    def test_rounding_half_up_and_midnight_wrap(self):
        self.assertEqual(clock(359.5), "06:00")
        self.assertEqual(clock(359.49), "05:59")
        self.assertEqual(clock(1439.5), "00:00")

    def test_reference_seasonality_and_default_site(self):
        rise_s, set_s = reference_events(date(2026, 12, 21))
        rise_w, set_w = reference_events(date(2026, 6, 21), SiteConfig())
        self.assertGreater(set_s - rise_s, set_w - rise_w)
        self.assertTrue(300 < rise_s < 360)
        self.assertTrue(1080 < set_s < 1200)

    def test_wff_leap_year_outputs_remain_finite_and_ordered(self):
        # The WFF phase is corrected for the Gregorian leap-day insertion.
        for day in (date(2028, 2, 28), date(2028, 2, 29), date(2028, 3, 1)):
            sunrise, sunset = wff_events(day)
            self.assertTrue(math.isfinite(sunrise))
            self.assertTrue(math.isfinite(sunset))
            self.assertLess(sunrise, sunset)

    def test_site_config_rejects_invalid_values(self):
        with self.assertRaises(ValueError):
            SiteConfig(latitude_deg=91)
        with self.assertRaises(ValueError):
            SiteConfig(longitude_deg=181)
        with self.assertRaises(ValueError):
            SiteConfig(utc_offset_hours=15)
        with self.assertRaises(ValueError):
            SiteConfig(zenith_deg=0)
        with self.assertRaises(ValueError):
            SiteConfig(latitude_deg=math.nan)
        with self.assertRaises(ValueError):
            SiteConfig(utc_offset_hours=3.5)
        with self.assertRaises(ValueError):
            SiteConfig(latitude_deg="north")

    def test_empty_or_invalid_statistics_are_rejected(self):
        with self.assertRaisesRegex(ValueError, "vazia"):
            metric_summary([])
        with self.assertRaisesRegex(ValueError, "não finitos"):
            metric_summary([1.0, math.inf])

    def test_empty_csv_is_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            with self.assertRaisesRegex(ValueError, "sem linhas"):
                write_csv([], Path(tmp) / "empty.csv")

    def test_polar_day_is_reported_explicitly(self):
        polar_site = SiteConfig(latitude_deg=89.0, longitude_deg=0.0, utc_offset_hours=0)
        with self.assertRaisesRegex(ValueError, "dia polar"):
            reference_events(date(2026, 6, 21), polar_site)

    def test_annual_csv(self):
        rows, failed_days = compare_year(2026)
        self.assertEqual(len(rows), 365)
        self.assertEqual(failed_days, [])
        self.assertEqual(rows[-1]["date"], "2026-12-31")
        self.assertTrue(all(r["wff_sunrise_min"] < r["wff_sunset_min"] for r in rows))
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "test.csv"
            write_csv(rows, path)
            with path.open(newline="", encoding="utf-8") as fp:
                self.assertEqual(len(list(csv.DictReader(fp))), 365)

    def test_report_rejects_invalid_tolerances_and_top_n(self):
        rows, _ = compare_year(2026)
        site = SiteConfig()
        with self.assertRaisesRegex(ValueError, "tolerâncias"):
            build_report_data(rows, (0.0,), 10, 2026, site)
        with self.assertRaisesRegex(ValueError, "top_n"):
            build_report_data(rows, (1.0,), 0, 2026, site)

    def test_gregorian_century_years_are_supported(self):
        for year, expected_days in ((1900, 365), (2000, 366), (2100, 365), (2400, 366)):
            with self.subTest(year=year):
                rows, failed = compare_year(year)
                self.assertEqual(len(rows), expected_days)
                self.assertEqual(failed, [])


if __name__ == "__main__":
    unittest.main()
