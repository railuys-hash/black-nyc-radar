"""Download official TLC taxi zone boundaries; retain real geography."""
import json,pathlib,urllib.request,urllib.parse
OUT=pathlib.Path("data/zones.json")
def convert(doc):
    zones={}
    for f in doc["features"]:
        p=f["properties"]
        if str(p.get("borough","")).lower()!="manhattan":continue
        k=p.get("locationid",p.get("location_id",p.get("LocationID")))
        if k is None:continue
        g=f.get("geometry") or {}
        if g.get("type") not in ("Polygon","MultiPolygon"):continue
        c=g["coordinates"]
        zones[str(int(k))]=c if g["type"]=="MultiPolygon" else [c]
    if len(zones)<45:raise ValueError("Too few Manhattan taxi zones: "+str(len(zones)))
    return zones
def main():
    if OUT.exists():
        z=json.loads(OUT.read_text())
        if len(z)>=45:return
    urls=["https://data.cityofnewyork.us/resource/8meu-9t5y.geojson?"+urllib.parse.urlencode({"$where":"borough='Manhattan'","$limit":500}),
          "https://data.cityofnewyork.us/api/geospatial/d3c5-ddgc?method=export&format=GeoJSON"]
    for url in urls:
        try:
            req=urllib.request.Request(url,headers={"User-Agent":"BlackNYCRadar/3.0"})
            with urllib.request.urlopen(req,timeout=90) as r:doc=json.load(r)
            zones=convert(doc);OUT.parent.mkdir(exist_ok=True);OUT.write_text(json.dumps(zones,separators=(",",":")));return
        except Exception as e: print(type(e).__name__,str(e)[:200])
    raise RuntimeError("Official Manhattan taxi zone geometry unavailable")
if __name__=="__main__":main()
