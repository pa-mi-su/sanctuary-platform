import datetime,importlib.util,pathlib,unittest
spec=importlib.util.spec_from_file_location('midnight',pathlib.Path(__file__).with_name('verify-dev-midnight.py'))
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
class MidnightBoundaryTest(unittest.TestCase):
    def test_uses_utc_instead_of_the_host_or_browser_zone(self):
        now=datetime.datetime(2026,11,30,18,59,tzinfo=datetime.timezone(datetime.timedelta(hours=-5)))
        self.assertEqual(datetime.datetime(2026,12,1,tzinfo=datetime.timezone.utc),module.next_midnight(now))
    def test_exact_midnight_selects_the_following_boundary(self):
        self.assertEqual(datetime.datetime(2027,1,1,tzinfo=datetime.timezone.utc),module.next_midnight(datetime.datetime(2026,12,31,tzinfo=datetime.timezone.utc)))
    def test_leap_day_and_year_rollovers(self):
        self.assertEqual(datetime.datetime(2028,2,29,tzinfo=datetime.timezone.utc),module.next_midnight(datetime.datetime(2028,2,28,23,59,tzinfo=datetime.timezone.utc)))
if __name__=='__main__':unittest.main()
