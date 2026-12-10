import datetime, unittest
from update import candidates,combine
class TestUpdate(unittest.TestCase):
 def test_months(self): self.assertEqual(next(candidates(datetime.date(2026,1,1))),"2025-12")
 def test_counts(self):
  c=combine([("uber",1,7,125,100),("lyft",1,7,125,30),("other",1,7,125,200)],{1:10})
  self.assertEqual(c["all"]["1-7"]["125"],13)
  self.assertEqual(c["uber"]["1-7"]["125"],10)
  self.assertEqual(c["lyft"]["1-7"]["125"],3)
if __name__=="__main__":unittest.main()
