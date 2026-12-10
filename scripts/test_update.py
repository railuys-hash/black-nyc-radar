import datetime, unittest
from update import candidates,combine,aggregate,month_days
class TestUpdate(unittest.TestCase):
 def test_months(self): self.assertEqual(next(candidates(datetime.date(2026,1,1))),"2025-12")
 def test_counts(self):
  c=combine([("uber",1,7,125,100),("lyft",1,7,125,30),("other",1,7,125,200)],{1:10})
  self.assertEqual(c["all"]["1-7"]["125"],13)
  self.assertEqual(c["uber"]["1-7"]["125"],10)
  self.assertEqual(c["lyft"]["1-7"]["125"],3)
 def test_airport_long(self):
  a=aggregate([("uber",1,7,125,100,20,30),("lyft",1,7,125,30,5,10)],{1:10})
  self.assertEqual(a["airport"]["all"]["1-7"]["125"],2.5)
  self.assertEqual(a["long"]["all"]["1-7"]["125"],4)
  self.assertEqual(a["counts"]["all"]["1-7"]["125"],13)
 def test_calendar(self):
  self.assertEqual(sum(month_days("2025-12").values()),31)
if __name__=="__main__":unittest.main()
