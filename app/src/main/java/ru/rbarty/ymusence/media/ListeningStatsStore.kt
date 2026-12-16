package ru.rbarty.ymusence.media
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

data class ArtistStat(val name:String,val timeMs:Long,val plays:Int)
data class TrackStat(val title:String,val artist:String,val timeMs:Long,val plays:Int)
data class DayStat(val date:String,val timeMs:Long,val plays:Int)
data class StatsSnapshot(val timeMs:Long=0,val plays:Int=0,val tracks:Int=0,val artists:List<ArtistStat> = emptyList(),val topTracksByTime:List<TrackStat> = emptyList(),val topTracksByPlays:List<TrackStat> = emptyList(),val apps:Map<String,Long> = emptyMap(),val days:List<DayStat> = emptyList())
object ListeningStatsStore {
 private const val PREF="listening_statistics";private const val KEY="history_v1";private const val MAX_DELTA=3000L
 private val lock=Any();private var prefs:android.content.SharedPreferences?=null;private var root=JSONObject()
 private var last:MusicTrack?=null;private var lastKey:String?=null;private var wasPlaying=false;private var lastElapsed=0L;private var lastWall=0L
 private val flow=MutableStateFlow(StatsSnapshot());val snapshot=flow.asStateFlow()
 fun initialize(c:Context)=synchronized(lock){if(prefs!=null)return@synchronized;prefs=c.applicationContext.getSharedPreferences(PREF,Context.MODE_PRIVATE);root=runCatching{JSONObject(prefs!!.getString(KEY,"{}")!!)}.getOrElse{JSONObject()};refresh("all")}
 fun record(t:MusicTrack?)=synchronized(lock){if(prefs==null)return@synchronized;val elapsed=android.os.SystemClock.elapsedRealtime();val wall=System.currentTimeMillis()
  if(last!=null&&wasPlaying){val delta=(elapsed-lastElapsed).coerceIn(0,MAX_DELTA);if(delta>0)addTime(last!!,delta,lastWall)}
  val key=t?.let{norm(it.artist)+"|"+norm(it.title)};val started=t?.isPlaying==true&&(!wasPlaying||key!=lastKey);if(started)addPlay(t!!,wall)
  last=t;lastKey=key;wasPlaying=t?.isPlaying==true;lastElapsed=elapsed;lastWall=wall
  if(started||t==null||elapsed%5000L<1100L)prefs?.edit()?.putString(KEY,root.toString())?.apply()
  refresh("all")
 }
 fun snapshotFor(period:String)=synchronized(lock){build(period)}
 private fun norm(v:String)=v.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ")
 private fun date(ms:Long)=Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
 private fun day(ms:Long):JSONObject{val days=root.optJSONObject("days")?:JSONObject().also{root.put("days",it)};return days.optJSONObject(date(ms))?:JSONObject().also{days.put(date(ms),it)}}
 private fun addPlay(t:MusicTrack,wall:Long){val key=norm(t.artist);val d=day(wall);d.put("plays",d.optInt("plays")+1);val ar=d.optJSONObject("artists")?:JSONObject().also{d.put("artists",it)};val a=ar.optJSONObject(key)?:JSONObject().also{ar.put(key,it)};a.put("name",t.artist).put("plays",a.optInt("plays")+1)
  val tracks=root.optJSONObject("tracks")?:JSONObject().also{root.put("tracks",it)};val tk=key+"|"+norm(t.title);val item=tracks.optJSONObject(tk)?:JSONObject().also{tracks.put(tk,it)};item.put("title",t.title).put("artist",t.artist).put("plays",item.optInt("plays")+1)
 }
 private fun addTime(t:MusicTrack,ms:Long,wall:Long){val key=norm(t.artist);val d=day(wall);d.put("time",d.optLong("time")+ms);val ar=d.optJSONObject("artists")?:JSONObject().also{d.put("artists",it)};val a=ar.optJSONObject(key)?:JSONObject().also{ar.put(key,it)};a.put("name",t.artist).put("time",a.optLong("time")+ms)
  val app=MediaAppNames.displayName(t.packageName,t.sourceAppName.ifBlank{t.packageName.ifBlank{"Unknown"}});val ap=d.optJSONObject("apps")?:JSONObject().also{d.put("apps",it)};ap.put(app,ap.optLong(app)+ms)
  val tracks=root.optJSONObject("tracks")?:JSONObject().also{root.put("tracks",it)};val tk=key+"|"+norm(t.title);val item=tracks.optJSONObject(tk)?:JSONObject().also{tracks.put(tk,it)};item.put("title",t.title).put("artist",t.artist).put("time",item.optLong("time")+ms)
 }
 private fun refresh(p:String){flow.value=build(p)}
 private fun build(period:String):StatsSnapshot{val today=LocalDate.now();val from=when(period){"day"->today;"week"->today.minusDays(6);"month"->today.minusDays(29);"year"->today.minusDays(364);else->LocalDate.MIN}
  val artists=linkedMapOf<String,MutableList<Any>>();val tracks=linkedMapOf<String,MutableList<Any>>();val apps=linkedMapOf<String,Long>();val days=mutableListOf<DayStat>();var total=0L;var plays=0
  val dj=root.optJSONObject("days")?:JSONObject();val di=dj.keys();while(di.hasNext()){val ds=di.next();val date=runCatching{LocalDate.parse(ds)}.getOrNull()?:continue;if(date<from||date>today)continue;val d=dj.optJSONObject(ds)?:continue;val tm=d.optLong("time");val pc=d.optInt("plays");days+=DayStat(ds,tm,pc);total+=tm;plays+=pc
   val ar=d.optJSONObject("artists")?:JSONObject();val ai=ar.keys();while(ai.hasNext()){val k=ai.next();val a=ar.optJSONObject(k)?:continue;val row=artists.getOrPut(k){mutableListOf(a.optString("name"),0L,0)};row[1]=(row[1] as Long)+a.optLong("time");row[2]=(row[2] as Int)+a.optInt("plays")}
   val tr=d.optJSONObject("tracks")?:JSONObject();val ti=tr.keys();while(ti.hasNext()){val k=ti.next();val t=tr.optJSONObject(k)?:continue;val row=tracks.getOrPut(k){mutableListOf(t.optString("title"),t.optString("artist"),0L,0)};row[2]=(row[2] as Long)+t.optLong("time");row[3]=(row[3] as Int)+t.optInt("plays")}
   val ap=d.optJSONObject("apps")?:JSONObject();val pi=ap.keys();while(pi.hasNext()){val k=pi.next();val displayName=MediaAppNames.displayName(k,k);apps[displayName]=(apps[displayName]?:0L)+ap.optLong(k)}
  }
  val trackStats=tracks.values.map{TrackStat(it[0] as String,it[1] as String,it[2] as Long,it[3] as Int)}
  return StatsSnapshot(total,plays,trackStats.size,artists.values.map{ArtistStat(it[0] as String,it[1] as Long,it[2] as Int)}.sortedByDescending{it.timeMs},trackStats.sortedByDescending{it.timeMs}.take(10),trackStats.sortedByDescending{it.plays}.take(10),apps,days.sortedBy{it.date})
 }
}