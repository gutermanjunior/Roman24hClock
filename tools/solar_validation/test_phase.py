"""Regressões de fase, modelos independentes e exportação."""
import json
import math
import unittest
from datetime import date, timedelta

import compare_solar as s


class PhaseTests(unittest.TestCase):
    def test_cycle(self):
        years = range(2000, 2400)
        self.assertEqual(sum(map(s.is_gregorian_leap_year, years)), 97)
        for year in years:
            days = (date(year+1, 1, 1) - date(year, 1, 1)).days
            self.assertEqual(days, 365 + s.is_gregorian_leap_year(year))

    def test_daily_step_across_400_years(self):
        day = date(2000, 1, 1)
        for _ in range(146097):
            old = s.continuous_day(day)
            day += timedelta(days=1)
            step_rad = (s.continuous_day(day) - old) * 0.0172142
            self.assertAlmostEqual(step_rad, math.tau / 365.2422, delta=1e-12)
        self.assertEqual(day, date(2400, 1, 1))

    def test_anchor(self):
        self.assertEqual(s.continuous_events(s.ANCHOR), s.wff_events(s.ANCHOR))

    def test_models_on_leap_day(self):
        d = date(2028, 2, 29)
        self.assertEqual(s.wff_events(d), s.wff_events(date(2026, 3, 1)))
        self.assertNotEqual(s.legacy_events(d), s.wff_events(d))

    def test_winter_polar(self):
        with self.assertRaisesRegex(ValueError, 'noite polar'):
            s.reference_events(date(2026, 12, 21), s.SiteConfig(80, 0, 0))

    def test_wrong_site(self):
        with self.assertRaises(ValueError):
            s.compare_year(2026, s.SiteConfig(0, 0, 0))

    def test_regression_and_crosscheck(self):
        rows, failed = s.compare_year(2028)
        self.assertFalse(failed)
        data = json.loads(json.dumps(s.compare_models(rows, 2028), allow_nan=False))
        for model, event, expected in [('wff', 'sunrise', 1.549), ('legacy', 'sunset', 1.679),
                                       ('continuous', 'sunset', 1.177)]:
            self.assertAlmostEqual(data[model][event]['max_abs_min'], expected, delta=.001)
        for event in ('sunrise', 'sunset'):
            self.assertLess(data['usno'][event]['max_abs_min'], .06)
        self.assertTrue(data['continuous']['within_proposed_limits'])
        self.assertFalse(s.compare_models(rows[:-1], 2028)['continuous']['within_proposed_limits'])
