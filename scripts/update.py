import calendar, datetime, json, pathlib, tempfile, urllib.request, urllib.error
import duckdb
OUT=pathlib.Path("data/radar.json")
BASE="https://d37ci6vzurychx.cloudfront.net/trip-data/fhvhv_tripdata_"
PROVIDERS=("all","uber","lyft")
METRICS=("counts","airport","long")
def candidates(today):
    for n in range(1,13):
        i=today.year*12+today.month-1-n
        yield f"{i//12:04d}-{i%12+1:02d}"
def combine(rows,days):
    counts={p:{} for p in PROVIDERS}
    for provider,day,hour,zone,n in rows:
        if provider not in ("uber","lyft"): continue
        for p in (provider,"all"):
            bucket=counts[p].setdefault(f"{day}-{hour}",{})
            bucket[str(zone)]=bucket.get(str(zone),0)+n/days[day]
    return counts
def aggregate(rows,days):
    return {m:combine([(*r[:4],r[i]) for r in rows],days) for i,m in enumerate(METRICS,4)}
def month_days(month):
    y,m=map(int,month.split("-"))
    return {d:sum(datetime.date(y,m,n).isoweekday()==d for n in range(1,calendar.monthrange(y,m)[1]+1)) for d in range(1,8)}
def main():
    today=datetime.date.today()
    old=json.loads(OUT.read_text()) if OUT.exists() else {}
    months=[]; recent=[]; days={i:0 for i in range(1,8)}
    db=duckdb.connect()
    cache=pathlib.Path("data/monthly");cache.mkdir(parents=True,exist_ok=True)
    def fetch(month,tmp):
        saved=cache/(month+".json")
        if saved.exists():
            return json.loads(saved.read_text())
        url=BASE+month+".parquet"
        try:
            with urllib.request.urlopen(urllib.request.Request(url,method="HEAD"),timeout=30): pass
        except urllib.error.HTTPError as e:
            if e.code in (403,404): return None
            raise
        path=pathlib.Path(tmp)/"month.parquet"
        with urllib.request.urlopen(url,timeout=120) as response, path.open("wb") as output:
            import shutil
            shutil.copyfileobj(response,output,1024*1024)
        rows=db.execute("""SELECT CASE hvfhs_license_num WHEN 'HV0003' THEN 'uber' WHEN 'HV0005' THEN 'lyft' ELSE 'other' END, isodow(pickup_datetime), hour(pickup_datetime), PULocationID, count(*), count(*) FILTER(WHERE DOLocationID IN (1,132,138)), count(*) FILTER(WHERE trip_miles>=10) FROM read_parquet(?) WHERE strftime(pickup_datetime,'%Y-%m')=? AND PULocationID IS NOT NULL AND hvfhs_license_num IN ('HV0003','HV0005') GROUP BY ALL""",[str(path),month]).fetchall()
        assert rows,month
        path.unlink()
        saved.write_text(json.dumps(rows,separators=(",",":")))
        return rows
    seasonal_month=f"{today.year-1:04d}-{today.month:02d}"
    with tempfile.TemporaryDirectory() as tmp:
        for month in candidates(today):
            if len(months)==3: break
            rows=fetch(month,tmp)
            if rows is None: continue
            recent.extend(rows);months.append(month)
            for d,n in month_days(month).items(): days[d]+=n
        seasonal=fetch(seasonal_month,tmp)
    if not months: raise RuntimeError("No TLC months available; retaining prior data")
    if old.get("months") and months[0]<old["months"].split(",")[0]: raise RuntimeError("Refusing stale data")
    payload={"schema":3,"months":",".join(months),**aggregate(recent,days)}
    if seasonal:
        payload["seasonal_month"]=seasonal_month
        payload["seasonal"]=aggregate(seasonal,month_days(seasonal_month))
    OUT.parent.mkdir(exist_ok=True)
    temp=OUT.with_suffix(".tmp")
    temp.write_text(json.dumps(payload,separators=(",",":"),sort_keys=True))
    temp.replace(OUT)
    # Keep cache bounded; never discard data for the selected periods.
    for f in cache.glob("*.json"):
        if f.stem not in months+[seasonal_month]: f.unlink()
if __name__=="__main__": main()
