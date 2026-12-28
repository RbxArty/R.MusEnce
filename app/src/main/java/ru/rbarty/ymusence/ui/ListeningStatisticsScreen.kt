package ru.rbarty.ymusence.ui

import ru.rbarty.ymusence.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import ru.rbarty.ymusence.media.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
private val SV: Color @Composable get() = if (LocalAppearance.current == "cosmic") Color(0xFF842BFF) else MaterialTheme.colorScheme.primary
private val SM: Color @Composable get() = if (LocalAppearance.current == "cosmic") Color(0xFFE000B8) else MaterialTheme.colorScheme.primary.copy(alpha = .78f)
private val SR: Color @Composable get() = if (LocalAppearance.current == "cosmic") Color(0xFFFF244D) else MaterialTheme.colorScheme.primary.copy(alpha = .56f)
private val SMuted: Color @Composable get() = Muted
private val SGlass: Color @Composable get() = Glass
@Composable fun ListeningStatisticsScreen(){var topTracksMode by remember{mutableStateOf("time")};var period by remember{mutableStateOf("all")};var selectedDate by remember{mutableStateOf<String?>(null)};var showWrapped by remember{mutableStateOf(false)};val live by ListeningStatsStore.snapshot.collectAsState();val yearStats=remember(live){ListeningStatsStore.snapshotFor("year")};val currentYear=LocalDate.now().year;val locale=LocalConfiguration.current.locales[0];val selectedDateLabel=selectedDate?.let{date->runCatching{LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM",locale))}.getOrDefault(date)};val stats=remember(period,live,selectedDate){selectedDate?.let{ListeningStatsStore.snapshotForDate(it)}?:ListeningStatsStore.snapshotFor(period)}
 Column(verticalArrangement=Arrangement.spacedBy(13.dp)){
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   Text(selectedDateLabel?.let { "${stringResource(R.string.statistics_overview)} · $it" } ?: stringResource(R.string.statistics_overview),color=Foreground,fontWeight=FontWeight.Bold,fontSize=12.sp)
   var expanded by remember{mutableStateOf(false)}
   Box{
     Row(
       Modifier
         .background(Brush.linearGradient(listOf(SV.copy(alpha=.22f),SM.copy(alpha=.16f),SR.copy(alpha=.13f))),RoundedCornerShape(15.dp))
         .border(1.dp,Brush.linearGradient(listOf(SV.copy(alpha=.7f),SM.copy(alpha=.5f),SR.copy(alpha=.45f))),RoundedCornerShape(15.dp))
         .clip(RoundedCornerShape(15.dp))
         .clickable{expanded=true}
         .padding(horizontal=11.dp,vertical=8.dp),
       verticalAlignment=Alignment.CenterVertically,
       horizontalArrangement=Arrangement.spacedBy(8.dp)
     ){
       Box(Modifier.size(29.dp).background(Brush.linearGradient(listOf(SV,SM,SR)),RoundedCornerShape(9.dp)),contentAlignment=Alignment.Center){
         Text("◷",color=Foreground,fontSize=17.sp,fontWeight=FontWeight.Bold)
       }
       Column(verticalArrangement=Arrangement.spacedBy(1.dp)){
         Text(selectedDateLabel ?: periodName(period),color=Foreground,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
         Text("⌄",color=if(LocalAppearance.current == "cosmic") Color(0xFFE8B7FF) else Foreground,fontSize=10.sp)
       }
     }
     DropdownMenu(
       expanded=expanded,
       onDismissRequest={expanded=false},
       modifier=Modifier
         .widthIn(min=150.dp, max=220.dp)
         .background(SGlass,RoundedCornerShape(18.dp))
         .border(
           1.dp,Brush.linearGradient(listOf(SV.copy(alpha=.7f),SM.copy(alpha=.5f),SR.copy(alpha=.45f))),
           RoundedCornerShape(18.dp)
         )
         .clip(RoundedCornerShape(18.dp)),
       shape=RoundedCornerShape(18.dp),
       containerColor=Color.Transparent,
       tonalElevation=0.dp,
       shadowElevation=16.dp
     ){
       Column(
         Modifier.background(SGlass,RoundedCornerShape(16.dp)).padding(vertical=5.dp)
       ){
         listOf("day","week","month","year","all").forEach{option->
           DropdownMenuItem(
             text={
               Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                 Text(periodName(option),color=Foreground,fontSize=12.sp,fontWeight=if(period==option) FontWeight.Bold else FontWeight.Normal)
                 if(period==option) Text("✓",color=SM,fontSize=13.sp,fontWeight=FontWeight.Bold)
               }
             },
             onClick={period=option;selectedDate=null;expanded=false}
           )
         }
       }
     }
   }
 }
 Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.End) {
    TextButton(onClick={showWrapped=true}) {
      Text(stringResource(R.string.wrapped_open), color=AccentText, fontWeight=FontWeight.SemiBold)
    }
  }
  if(showWrapped) MusicWrappedDialog(yearStats,currentYear){showWrapped=false}
  if(period=="year"||period=="all") StatPanel(stringResource(R.string.statistics_activity_year)){ActivityCalendar(live.days,selectedDate){selectedDate=it}}
 ListeningHistoryBackupControls()
 if(stats.timeMs>0L||stats.plays>0) Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
   if(stats.timeMs>0L) StatTile(stringResource(R.string.statistics_total_time),formatTime(stats.timeMs),Modifier.weight(1f))
   if(stats.plays>0) StatTile(stringResource(R.string.statistics_plays),stats.plays.toString(),Modifier.weight(1f))
 }
 if(stats.tracks>0||stats.artists.isNotEmpty()) Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
   if(stats.tracks>0) StatTile(stringResource(R.string.statistics_unique_tracks),stats.tracks.toString(),Modifier.weight(1f))
   if(stats.artists.isNotEmpty()) StatTile(stringResource(R.string.statistics_artists),stats.artists.size.toString(),Modifier.weight(1f))
 }
 if(stats.artists.isNotEmpty()){
   StatPanel(stringResource(R.string.statistics_favourite_artists)){PieChart(stats.artists.associate{it.name to it.timeMs}, stringResource(R.string.statistics_other))}
   StatPanel(stringResource(R.string.statistics_top_artists_time)){stats.artists.take(10).forEachIndexed{i,a->Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text("${i+1}. ${a.name}",color=Foreground,fontSize=12.sp,modifier=Modifier.weight(1f));Text(formatTime(a.timeMs),color=SMuted,fontSize=11.sp)};LinearProgressIndicator(progress={a.timeMs.toFloat()/stats.artists.first().timeMs.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(8.dp)),color=SM,trackColor=Foreground.copy(alpha=.07f))}}}
 }
 if(stats.topTracksByTime.isNotEmpty()||stats.topTracksByPlays.isNotEmpty()) {
   TopTracksPanel(stats,topTracksMode){topTracksMode=it}
 }
 if(stats.apps.isNotEmpty()) StatPanel(stringResource(R.string.statistics_by_apps)){PieChart(stats.apps, stringResource(R.string.statistics_other))}
 }}


@Composable
private fun MusicWrappedDialog(stats: StatsSnapshot, year: Int, onDismiss: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val pageCount = 5
    val topArtist = stats.artists.firstOrNull()
    val topTrack = stats.topTracksByTime.firstOrNull()
    val topApp = stats.apps.maxByOrNull { it.value }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxWidth(.94f).widthIn(max = 520.dp).fillMaxHeight(.86f)
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(SV.copy(alpha=.96f), SM.copy(alpha=.88f), SR.copy(alpha=.78f))))
                .border(1.dp, Color.White.copy(alpha=.25f), RoundedCornerShape(30.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("R.MusEnce", color=Color.White, fontWeight=FontWeight.Bold, fontSize=15.sp)
                TextButton(onClick=onDismiss) { Text(stringResource(R.string.wrapped_close), color=Color.White) }
            }
            AnimatedContent(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                targetState=page,
                transitionSpec={
                    (fadeIn(tween(240)) + scaleIn(initialScale=.96f, animationSpec=tween(280)))
                        .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale=.98f, animationSpec=tween(180)))
                },
                label="music_wrapped_story"
            ) { current ->
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.Center
                ) {
                    when(current) {
                        0 -> {
                            Text(year.toString(), color=Color.White.copy(alpha=.82f), fontSize=19.sp, fontWeight=FontWeight.SemiBold)
                            Spacer(Modifier.height(18.dp))
                            Text(stringResource(R.string.wrapped_title), color=Color.White, fontSize=34.sp, lineHeight=40.sp, fontWeight=FontWeight.ExtraBold, textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.wrapped_year_label), color=Color.White.copy(alpha=.78f), fontSize=11.sp, fontWeight=FontWeight.Bold, letterSpacing=1.5.sp)
                        }
                        1 -> {
                            Text(stringResource(R.string.wrapped_total_time), color=Color.White.copy(alpha=.82f), fontSize=14.sp)
                            Spacer(Modifier.height(14.dp))
                            Text(formatTime(stats.timeMs), color=Color.White, fontSize=42.sp, fontWeight=FontWeight.ExtraBold, textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.height(22.dp))
                            Text(stringResource(R.string.wrapped_plays, stats.plays), color=Color.White, fontSize=17.sp, fontWeight=FontWeight.SemiBold)
                        }
                        2 -> {
                            Text(stringResource(R.string.wrapped_top_artist), color=Color.White.copy(alpha=.82f), fontSize=14.sp)
                            Spacer(Modifier.height(18.dp))
                            Text(topArtist?.name ?: stringResource(R.string.wrapped_empty), color=Color.White, fontSize=30.sp, lineHeight=36.sp, fontWeight=FontWeight.ExtraBold, textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            topArtist?.let { Spacer(Modifier.height(12.dp)); Text(formatTime(it.timeMs), color=Color.White.copy(alpha=.82f), fontSize=16.sp) }
                        }
                        3 -> {
                            Text(stringResource(R.string.wrapped_top_track), color=Color.White.copy(alpha=.82f), fontSize=14.sp)
                            Spacer(Modifier.height(18.dp))
                            Text(topTrack?.title ?: stringResource(R.string.wrapped_empty), color=Color.White, fontSize=28.sp, lineHeight=34.sp, fontWeight=FontWeight.ExtraBold, textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            topTrack?.let { Spacer(Modifier.height(9.dp)); Text(it.artist, color=Color.White.copy(alpha=.84f), fontSize=15.sp, textAlign=androidx.compose.ui.text.style.TextAlign.Center); Spacer(Modifier.height(12.dp)); Text(formatTime(it.timeMs), color=Color.White.copy(alpha=.82f), fontSize=14.sp) }
                        }
                        else -> {
                            Text(stringResource(R.string.wrapped_top_app), color=Color.White.copy(alpha=.82f), fontSize=14.sp)
                            Spacer(Modifier.height(18.dp))
                            Text(topApp?.key ?: stringResource(R.string.wrapped_empty), color=Color.White, fontSize=30.sp, lineHeight=36.sp, fontWeight=FontWeight.ExtraBold, textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.wrapped_year_summary, stats.tracks, stats.artists.size), color=Color.White.copy(alpha=.84f), fontSize=14.sp, textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                Text("${page+1}/$pageCount", color=Color.White.copy(alpha=.75f), fontSize=11.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(page>0) TextButton(onClick={page--}) { Text(stringResource(R.string.wrapped_previous), color=Color.White) }
                    TextButton(onClick={if(page<pageCount-1) page++ else onDismiss()}) {
                        Text(if(page<pageCount-1) stringResource(R.string.wrapped_next) else stringResource(R.string.wrapped_close), color=Color.White, fontWeight=FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakPanel(days: List<DayStat>) {
    val streak = remember(days) { calculateListeningStreak(days) }
    StatPanel(stringResource(R.string.statistics_streak_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.statistics_streak_current), color = SMuted, fontSize = 10.sp)
                Text(stringResource(R.string.statistics_streak_days, streak.currentDays), color = Foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.statistics_streak_best), color = SMuted, fontSize = 10.sp)
                Text(stringResource(R.string.statistics_streak_days, streak.bestDays), color = Foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.statistics_streak_active_days), color = SMuted, fontSize = 10.sp)
                Text(streak.activeDays.toString(), color = Foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val today = LocalDate.now()
            streak.recentDays.forEachIndexed { index, active ->
                val date = today.minusDays((6 - index).toLong())
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.size(27.dp)
                            .background(if (active) SM.copy(alpha = .9f) else SGlass, RoundedCornerShape(50)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (active) "✓" else "·", color = if (active) Color.White else SMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, LocalConfiguration.current.locales[0]),
                        color = SMuted,
                        fontSize = 9.sp
                    )
                }
            }
        }
        Text(stringResource(R.string.statistics_streak_hint), color = SMuted, fontSize = 10.sp)
    }
}

@Composable private fun TopTracksPanel(stats:StatsSnapshot,mode:String,onModeChange:(String)->Unit){
 val byTime=mode=="time"
 val tracks=if(byTime) stats.topTracksByTime else stats.topTracksByPlays
 val maximum=if(byTime) (tracks.maxOfOrNull{it.timeMs}?.coerceAtLeast(1L)?:1L).toFloat() else (tracks.maxOfOrNull{it.plays}?.coerceAtLeast(1)?:1).toFloat()
 Column(
   Modifier.fillMaxWidth()
     .background(SGlass,RoundedCornerShape(19.dp))
     .border(1.dp,Brush.linearGradient(listOf(SV.copy(alpha=.5f),SM.copy(alpha=.35f),SR.copy(alpha=.3f))),RoundedCornerShape(19.dp))
     .padding(14.dp),
   verticalArrangement=Arrangement.spacedBy(11.dp)
 ){
   Text(stringResource(R.string.statistics_top_tracks_title),color=Foreground,fontSize=11.sp,fontWeight=FontWeight.Bold)
   Row(
     Modifier.fillMaxWidth().background(Foreground.copy(alpha=.045f),RoundedCornerShape(13.dp)).padding(3.dp),
     horizontalArrangement=Arrangement.spacedBy(4.dp)
   ){
     TrackModeButton(stringResource(R.string.statistics_top_tracks_mode_time),byTime,Modifier.weight(1f)){onModeChange("time")}
     TrackModeButton(stringResource(R.string.statistics_top_tracks_mode_plays),!byTime,Modifier.weight(1f)){onModeChange("plays")}
   }
   if(tracks.isEmpty()){
     EmptyStats()
   }else{
     tracks.take(10).forEachIndexed{i,t->
       val value=if(byTime) t.timeMs.toFloat()/maximum.toFloat() else t.plays.toFloat()/maximum.toFloat()
       Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
         Row(verticalAlignment=Alignment.CenterVertically){
           Column(Modifier.weight(1f)){
             Text("${i+1}. ${t.title}",color=Foreground,fontSize=12.sp,maxLines=2)
             Text(t.artist,color=SMuted,fontSize=10.sp,maxLines=2)
           }
           Text(if(byTime) formatTime(t.timeMs) else t.plays.toString(),color=SMuted,fontSize=11.sp)
         }
         LinearProgressIndicator(
           progress={value.coerceIn(0f,1f)},
           modifier=Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(8.dp)),
           color=SM,trackColor=Foreground.copy(alpha=.07f)
         )
       }
     }
   }
 }
}
@Composable private fun TrackModeButton(label:String,selected:Boolean,modifier:Modifier=Modifier,onClick:()->Unit){
 val shape=RoundedCornerShape(10.dp)
 Box(
   modifier.clip(shape)
     .then(if(selected) Modifier.background(Brush.linearGradient(listOf(SV.copy(alpha=.42f),SM.copy(alpha=.32f),SR.copy(alpha=.25f)))).border(1.dp,Brush.linearGradient(listOf(SV.copy(alpha=.65f),SM.copy(alpha=.5f),SR.copy(alpha=.4f))),shape) else Modifier)
     .clickable(onClick=onClick)
     .padding(horizontal=8.dp,vertical=9.dp),
   contentAlignment=Alignment.Center
 ){
   Text(label,color=if(selected) Foreground else SMuted,fontSize=10.sp,fontWeight=if(selected) FontWeight.Bold else FontWeight.Medium,maxLines=2)
 }
}

@Composable private fun ListeningHistoryBackupControls(){
 val context=LocalContext.current
 var backupJson by remember{mutableStateOf("")}
 var message by remember{mutableStateOf("")}
 val exportLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
   if(uri!=null){
     val saved=runCatching{
       context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(backupJson)}
         ?:throw IllegalStateException("Unable to open destination")
     }.isSuccess
     message=context.getString(if(saved) R.string.statistics_backup_exported else R.string.statistics_backup_failed)
   }
 }
 val importLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
   if(uri!=null){
     val restored=runCatching{
       val raw=context.contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}
         ?:throw IllegalStateException("Unable to read backup")
       ListeningStatsStore.initialize(context)
       ListeningStatsStore.importHistoryJson(raw)
     }.getOrDefault(false)
     message=context.getString(if(restored) R.string.statistics_backup_imported else R.string.statistics_backup_invalid)
   }
 }
 StatPanel(stringResource(R.string.statistics_backup)){
   Text(stringResource(R.string.statistics_backup_description),color=SMuted,fontSize=11.sp,lineHeight=16.sp)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
     TextButton(onClick={
       ListeningStatsStore.initialize(context)
       backupJson=ListeningStatsStore.exportHistoryJson()
       exportLauncher.launch("R.MusEnce-listening-history.json")
     },modifier=Modifier.weight(1f)){
       Text(stringResource(R.string.statistics_export),color=if(LocalAppearance.current == "cosmic") Color(0xFFFFB1EF) else Foreground,fontSize=11.sp)
     }
     TextButton(onClick={importLauncher.launch(arrayOf("application/json","text/*"))},modifier=Modifier.weight(1f)){
       Text(stringResource(R.string.statistics_import),color=if(LocalAppearance.current == "cosmic") Color(0xFFFFB1EF) else Foreground,fontSize=11.sp)
     }
   }
   if(message.isNotBlank()) Text(message,color=SMuted,fontSize=10.sp)
 }
}

@Composable private fun StatTile(t:String,v:String,m:Modifier)=Column(m.background(SGlass,RoundedCornerShape(17.dp)).border(1.dp,SV.copy(alpha=if(LocalAppearance.current=="cosmic") .22f else .30f),RoundedCornerShape(17.dp)).padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){Text(t,color=SMuted,fontSize=9.sp,fontWeight=FontWeight.SemiBold);Text(v,color=Foreground,fontSize=20.sp,fontWeight=FontWeight.Bold)}
@Composable private fun StatPanel(t:String,c:@Composable ColumnScope.()->Unit)=Column(Modifier.fillMaxWidth().background(SGlass,RoundedCornerShape(19.dp)).border(1.dp,Brush.linearGradient(listOf(SV.copy(alpha=.5f),SM.copy(alpha=.35f),SR.copy(alpha=.3f))),RoundedCornerShape(19.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){Text(t,color=Foreground,fontSize=11.sp,fontWeight=FontWeight.Bold);c()}
@Composable private fun EmptyStats()=Text(stringResource(R.string.statistics_empty),color=SMuted,fontSize=12.sp)
@Composable private fun PieChart(v:Map<String,Long>,otherLabel:String){val colors=when(LocalAppearance.current){ "cosmic" -> listOf(SV,SM,SR,Color(0xFF9B63F0),Color(0xFFC64A9D),Color(0xFFE06A70)); "light" -> listOf(Color(0xFF5B21B6),Color(0xFFC026D3),Color(0xFFE11D48),Color(0xFF0E7490),Color(0xFF65A30D),Color(0xFFD97706)); else -> listOf(Color(0xFFA78BFA),Color(0xFFF472B6),Color(0xFFFB7185),Color(0xFF67E8F9),Color(0xFFA3E635),Color(0xFFFBBF24))};val sorted=v.entries.sortedByDescending{it.value};val top=sorted.take(5).map{it.key to it.value}.toMutableList();val rest=sorted.drop(5).sumOf{it.value};if(rest>0)top.add(otherLabel to rest);val e=top;val total=e.sumOf{it.second}.coerceAtLeast(1).toFloat();Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){Canvas(Modifier.size(112.dp)){var angle=-90f;e.forEachIndexed{i,x->val sweep=x.second/total*360;drawArc(colors[i%colors.size],angle,sweep,false,topLeft=Offset.Zero,size=Size(size.width,size.height),style=Stroke(17.dp.toPx(),cap=StrokeCap.Butt));angle+=sweep}};Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){e.forEachIndexed{i,x->Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(8.dp).background(colors[i%colors.size],RoundedCornerShape(2.dp)));Spacer(Modifier.width(5.dp));Text(x.first,color=Foreground,fontSize=10.sp,modifier=Modifier.weight(1f),maxLines=2);Text("${(x.second*100/total).toInt()}%",color=SMuted,fontSize=10.sp)}}}}}
@Composable private fun activityHeatBrush(alpha: Float): Brush = if (LocalAppearance.current == "cosmic") Brush.linearGradient(listOf(SV.copy(alpha = alpha), SM.copy(alpha = alpha), SR.copy(alpha = alpha))) else Brush.linearGradient(listOf(SV.copy(alpha = alpha)))

@Composable private fun ActivityCalendar(days:List<DayStat>,selectedDate:String?,onDateSelected:(String)->Unit){
 val values=days.associate{it.date to it.timeMs}
 val today=LocalDate.now()
 val start=today.minusDays(364).with(java.time.DayOfWeek.MONDAY)
 val dates=(0 until 371).map{start.plusDays(it.toLong())}
 val weeks=dates.chunked(7)
 val max=values.values.maxOrNull()?.coerceAtLeast(1)?:1
 val cell=14.dp
 val gap=3.dp
 val columnWidth=cell+gap
 val scrollState=androidx.compose.foundation.rememberScrollState()
 val locale=LocalConfiguration.current.locales[0]
 val monthLabels=weeks.mapIndexedNotNull{index,week->
   week.firstOrNull{it.dayOfMonth==1}?.let{index to it.month.getDisplayName(java.time.format.TextStyle.SHORT,locale)}
 }
 Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
   Row(verticalAlignment=Alignment.CenterVertically){
     Spacer(Modifier.width(36.dp))
     Row(Modifier.horizontalScroll(scrollState)){
       Box(Modifier.width(columnWidth*weeks.size).height(17.dp)){
         monthLabels.forEach{(index,label)->
           Text(label,color=SMuted,fontSize=9.sp,modifier=Modifier.offset(x=columnWidth*index).width(38.dp),maxLines=1)
         }
       }
     }
   }
   Row(verticalAlignment=Alignment.Top){
     Column(Modifier.width(36.dp).height(cell*7+gap*6),verticalArrangement=Arrangement.spacedBy(gap)){
       listOf(R.string.statistics_weekday_mon,R.string.statistics_weekday_tue,R.string.statistics_weekday_wed,R.string.statistics_weekday_thu,R.string.statistics_weekday_fri,R.string.statistics_weekday_sat,R.string.statistics_weekday_sun).forEach{label->
         Box(Modifier.size(width=36.dp,height=cell),contentAlignment=Alignment.CenterStart){
           Text(stringResource(label),color=SMuted,fontSize=9.sp,maxLines=1)
         }
       }
     }
     Row(Modifier.horizontalScroll(scrollState),horizontalArrangement=Arrangement.spacedBy(gap)){
       weeks.forEach{week->
         Column(verticalArrangement=Arrangement.spacedBy(gap)){
           week.forEach{date->
             val ms=if(date.isAfter(today)) 0L else values[date.toString()]?:0L
             val intensity = if (ms == 0L) 0f else (ms.toDouble() / max.toDouble()).toFloat().coerceIn(0f, 1f)
             val alpha = if (ms == 0L) 0f else (.32f + .68f * kotlin.math.sqrt(intensity)).coerceIn(.32f, 1f)
             val isSelected = selectedDate == date.toString()
             Box(Modifier.size(cell).clip(RoundedCornerShape(2.dp)).clickable(enabled=!date.isAfter(today)){onDateSelected(date.toString())}.then(
               when {
                 isSelected -> Modifier
                   .background(activityHeatBrush(1f))
                   .border(1.5.dp, Color.Gray, RoundedCornerShape(2.dp))
                 ms == 0L -> Modifier
                   .background(Color.Transparent)
                   .border(1.dp, Color.Gray.copy(alpha = .7f), RoundedCornerShape(2.dp))
                 else -> Modifier.background(activityHeatBrush(alpha))
               }
             ))
           }
         }
       }
     }
   }
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
     Text(stringResource(R.string.statistics_less),color=SMuted,fontSize=9.sp)
     Spacer(Modifier.width(4.dp))
     listOf(.08f,.25f,.5f,.75f,1f).forEach{alpha->
       Box(Modifier.size(10.dp).background(activityHeatBrush(alpha),RoundedCornerShape(1.dp)))
       Spacer(Modifier.width(3.dp))
     }
     Text(stringResource(R.string.statistics_more),color=SMuted,fontSize=9.sp)
   }
 }
}
@Composable private fun periodName(p:String)=stringResource(when(p){"day"->R.string.statistics_today;"week"->R.string.statistics_week;"month"->R.string.statistics_month;"year"->R.string.statistics_year;else->R.string.statistics_all_time})
@Composable private fun formatTime(ms:Long):String{val h=(ms/3600000).toInt();val m=(ms%3600000/60000).toInt();return if(h>0)stringResource(R.string.statistics_hours_minutes,h,m) else stringResource(R.string.statistics_minutes,m)}
