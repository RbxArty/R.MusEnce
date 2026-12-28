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
@Composable fun ListeningStatisticsScreen(){var topTracksMode by remember{mutableStateOf("time")};var period by remember{mutableStateOf("all")};var selectedDate by remember{mutableStateOf<String?>(null)};val live by ListeningStatsStore.snapshot.collectAsState();val locale=LocalConfiguration.current.locales[0];val selectedDateLabel=selectedDate?.let{date->runCatching{LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM",locale))}.getOrDefault(date)};val stats=remember(period,live,selectedDate){selectedDate?.let{ListeningStatsStore.snapshotForDate(it)}?:ListeningStatsStore.snapshotFor(period)}
 Column(verticalArrangement=Arrangement.spacedBy(13.dp)){
 ComparisonCard(period, live)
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
 if(period=="year"||period=="all") StatPanel("activity_year", stringResource(R.string.statistics_activity_year)){ActivityCalendar(live.days,selectedDate){selectedDate=it}}
 ListeningHistoryBackupControls()
 if(stats.timeMs>0L||stats.plays>0) Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
   if(stats.timeMs>0L) StatTile("total_time",stringResource(R.string.statistics_total_time),formatTime(stats.timeMs),Modifier.weight(1f))
   if(stats.plays>0) StatTile("plays",stringResource(R.string.statistics_plays),stats.plays.toString(),Modifier.weight(1f))
 }
 if(stats.tracks>0||stats.artists.isNotEmpty()) Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
   if(stats.tracks>0) StatTile("unique_tracks",stringResource(R.string.statistics_unique_tracks),stats.tracks.toString(),Modifier.weight(1f))
   if(stats.artists.isNotEmpty()) StatTile("artists",stringResource(R.string.statistics_artists),stats.artists.size.toString(),Modifier.weight(1f))
 }
 if(stats.artists.isNotEmpty()){
   StatPanel("favorite_artists", stringResource(R.string.statistics_favourite_artists)){PieChart(stats.artists.associate{it.name to it.timeMs}, stringResource(R.string.statistics_other))}
   StatPanel("top_artists_time", stringResource(R.string.statistics_top_artists_time)){stats.artists.take(10).forEachIndexed{i,a->Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text("${i+1}. ${a.name}",color=Foreground,fontSize=12.sp,modifier=Modifier.weight(1f));Text(formatTime(a.timeMs),color=SMuted,fontSize=11.sp)};LinearProgressIndicator(progress={a.timeMs.toFloat()/stats.artists.first().timeMs.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(8.dp)),color=SM,trackColor=Foreground.copy(alpha=.07f))}}}
 }
 if(stats.topTracksByTime.isNotEmpty()||stats.topTracksByPlays.isNotEmpty()) {
   HideableUiSection(stringResource(R.string.statistics_top_tracks), stableKey = "statistics_top_tracks") { TopTracksPanel(stats,topTracksMode){topTracksMode=it} }
 }
 if(stats.apps.isNotEmpty()) StatPanel("by_apps", stringResource(R.string.statistics_by_apps)){PieChart(stats.apps, stringResource(R.string.statistics_other))}
 }}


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
 StatPanel("backup", stringResource(R.string.statistics_backup)){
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

@Composable private fun StatTile(id:String,t:String,v:String,m:Modifier)=HideableUiSection(t,m,"stat_tile_$id") {
    Column(Modifier.fillMaxWidth().background(SGlass,RoundedCornerShape(17.dp)).border(1.dp,SV.copy(alpha=if(LocalAppearance.current=="cosmic") .22f else .30f),RoundedCornerShape(17.dp)).padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Text(t,color=SMuted,fontSize=9.sp,fontWeight=FontWeight.SemiBold)
        Text(v,color=Foreground,fontSize=20.sp,fontWeight=FontWeight.Bold)
    }
}
@Composable private fun StatPanel(id:String,t:String,c:@Composable ColumnScope.()->Unit)=HideableUiSection(t,stableKey="stat_panel_$id") {
    Column(Modifier.fillMaxWidth().background(SGlass,RoundedCornerShape(19.dp)).border(1.dp,Brush.linearGradient(listOf(SV.copy(alpha=.5f),SM.copy(alpha=.35f),SR.copy(alpha=.3f))),RoundedCornerShape(19.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
        Text(t,color=Foreground,fontSize=11.sp,fontWeight=FontWeight.Bold)
        c()
    }
}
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

@Composable
private fun ComparisonCard(period: String, live: StatsSnapshot) {
    val (current, previous) = remember(period, live) { ListeningStatsStore.comparisonFor(period) }
    val shape = RoundedCornerShape(19.dp)
    Column(
        Modifier.fillMaxWidth().background(SGlass, shape)
            .border(1.dp, Brush.linearGradient(listOf(SV.copy(alpha = .55f), SM.copy(alpha = .38f), SR.copy(alpha = .3f))), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.statistics_comparison), color = Foreground, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.statistics_comparison_previous), color = SMuted, fontSize = 9.sp)
        }
        ComparisonMetric(stringResource(R.string.statistics_total_time), formatTime(current.timeMs), formatTime(previous.timeMs), current.timeMs, previous.timeMs)
        ComparisonMetric(stringResource(R.string.statistics_plays), current.plays.toString(), previous.plays.toString(), current.plays.toLong(), previous.plays.toLong())
        ComparisonMetric(stringResource(R.string.statistics_unique_tracks), current.tracks.toString(), previous.tracks.toString(), current.tracks.toLong(), previous.tracks.toLong())
        ComparisonMetric(stringResource(R.string.statistics_artists), current.artists.size.toString(), previous.artists.size.toString(), current.artists.size.toLong(), previous.artists.size.toLong())
        val currentTrack = current.topTracksByTime.firstOrNull()
        val previousTrack = previous.topTracksByTime.firstOrNull()
        if (currentTrack != null || previousTrack != null) {
            Divider(color = Foreground.copy(alpha = .09f))
            Text(stringResource(R.string.statistics_comparison_top_track), color = SMuted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Text(currentTrack?.let { "${it.title} · ${it.artist}" } ?: "—", color = Foreground, fontSize = 11.sp, maxLines = 2)
            Text(stringResource(R.string.statistics_comparison_previous) + ": " + (previousTrack?.let { "${it.title} · ${it.artist}" } ?: "—"), color = SMuted, fontSize = 10.sp, maxLines = 2)
        }
        val currentArtist = current.artists.firstOrNull()
        val previousArtist = previous.artists.firstOrNull()
        if (currentArtist != null || previousArtist != null) {
            Text(stringResource(R.string.statistics_comparison_top_artist), color = SMuted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Text(currentArtist?.name ?: "—", color = Foreground, fontSize = 11.sp, maxLines = 1)
            Text(stringResource(R.string.statistics_comparison_previous) + ": " + (previousArtist?.name ?: "—"), color = SMuted, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ComparisonMetric(label: String, currentLabel: String, previousLabel: String, current: Long, previous: Long) {
    val difference = current - previous
    val changeLabel = when {
        previous == 0L && current == 0L -> "0%"
        previous == 0L -> "NEW"
        else -> (if (difference > 0) "+" else "") + ((difference * 100.0 / previous).toInt()).toString() + "%"
    }
    val changeColor = when {
        difference > 0L -> SuccessText
        difference < 0L -> WarningText
        else -> SMuted
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Foreground, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text(changeLabel, color = changeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(currentLabel, color = Foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.statistics_comparison_previous) + ": " + previousLabel, color = SMuted, fontSize = 10.sp)
        }
    }
}

@Composable private fun periodName(p:String)=stringResource(when(p){"day"->R.string.statistics_today;"week"->R.string.statistics_week;"month"->R.string.statistics_month;"year"->R.string.statistics_year;else->R.string.statistics_all_time})
@Composable private fun formatTime(ms:Long):String{val h=(ms/3600000).toInt();val m=(ms%3600000/60000).toInt();return if(h>0)stringResource(R.string.statistics_hours_minutes,h,m) else stringResource(R.string.statistics_minutes,m)}
