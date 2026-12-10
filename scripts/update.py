import calendar, datetime, json, pathlib, tempfile, urllib.request
import duckdb
OUT=pathlib.Path("data/radar.json")
BASE="https://d37ci6vzurychx.cloudfront.net/trip-data/fhvhv_tripdata_"
def candidates(today):
    for n in range(1,13):
        i=today.year*12+today.month-1-n
        yield f"{i//12:04d}-{i%12+1:02d}"
def combine(rows,days):
    counts={p:{} for p in ("all","uber","lyft")}
    for provider,day,hour,zone,n in rows:
        if provider not in ("uber","lyft"): continue
        for p in (provider,"all"):
            bucket=counts[p].setdefault(f"{day}-{hour}",{})
            bucket[str(zone)]=bucket.get(str(zone),0)+n/days[day]
    return counts
def main():
    today=datetime.date.today()
    old=json.loads(OUT.read_text()) if OUT.exists() else {}
    months=[]; rows=[]; days={i:0 for i in range(1,8)}
    db=duckdb.connect()
    with tempfile.TemporaryDirectory() as tmp:
        for month in candidates(today):
            if len(months)==3: break
            url=BASE+month+".parquet"
            try:
                with urllib.request.urlopen(urllib.request.Request(url,method="HEAD"),timeout=30): pass
            except urllib.error.HTTPError as e:
                if e.code in (403,404): continue
                raise
            path=pathlib.Path(tmp)/"month.parquet"
            urllib.request.urlretrieve(url,path)
            result=db.execute("""SELECT CASE hvfhs_license_num WHEN 'HV0003' THEN 'uber' WHEN 'HV0005' THEN 'lyft' ELSE 'other' END, isodow(pickup_datetime), hour(pickup_datetime), PULocationID, count(*) FROM read_parquet(?) WHERE strftime(pickup_datetime,'%Y-%m')=? AND PULocationID IS NOT NULL GROUP BY ALL""",[str(path),month]).fetchall()
            assert result,month
            rows.extend(result);months.append(month)
            y,m=map(int,month.split("-"))
            for d in range(1,calendar.monthrange(y,m)[1]+1): days[datetime.date(y,m,d).isoweekday()]+=1
            path.unlink()
    if not months: raise RuntimeError("No TLC months available; retaining prior data")
    if old.get("months") and months[0]<old["months"].split(",")[0]: raise RuntimeError("Refusing stale data")
    payload={"months":",".join(months),"counts":combine(rows,days)}
    OUT.parent.mkdir(exist_ok=True)
    OUT.write_text(json.dumps(payload,separators=(",",":")))
if __name__=="__main__": main()
