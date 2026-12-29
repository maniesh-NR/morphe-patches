package test.chapters;
import android.app.Activity;
import android.content.res.Configuration;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.util.Log;
import app.morphe.extension.shared.ResourceUtils;
import android.content.Context;
import app.morphe.extension.youtube.patches.MoveChapterTitlePatch;
import app.morphe.extension.youtube.patches.MoveChapterTitlePatch.LandscapePosition;
import static app.morphe.extension.youtube.settings.Settings.*;
public class Main extends Activity {
 FrameLayout root; ViewGroup bottom,actions,outer,fullscreen,row; View time; TextView title,like;
 Context yt;
 int id(String name){return ResourceUtils.getIdentifier(0,name);}
 int res(String name,String type){return yt.getResources().getIdentifier(name,type,"app.morphe.android.youtube");}
 <T extends View> T find(String name){return bottom.findViewById(id(name));}
 int mode,clicks,likes,step,tries,times; int lengthIndex; int failures, passes; int[] lengths={100,250,500,1000}; VideoView media; int lastMediaPos; int[] hits=new int[4]; boolean modern;
 Handler h=new Handler(Looper.getMainLooper());
 void log(String s){Log.i("ChapterTest",mode+" modern="+modern+" step="+step+" "+s);}
 TextView label(String s){TextView t=new TextView(this);t.setText(s);t.setTextSize(14);t.setGravity(Gravity.CENTER_VERTICAL);t.setTextColor(-1);t.setSingleLine();t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;}
 public void onCreate(Bundle b){super.onCreate(b);
 try{
  if(getPackageManager().checkSignatures(getPackageName(),"app.morphe.android.youtube")!=0)throw new SecurityException("test keys differ");
  yt=createPackageContext("app.morphe.android.youtube",CONTEXT_INCLUDE_CODE|CONTEXT_IGNORE_SECURITY);
  yt=new ContextThemeWrapper(yt,res("Theme.YouTube.Dark","style"));
  ResourceUtils.target=yt;
  log("Installed YouTube "+getPackageManager().getPackageInfo(yt.getPackageName(),0).versionName);
 }catch(Exception e){throw new RuntimeException(e);}
 mode=getIntent().getIntExtra("mode",4);modern=getIntent().getBooleanExtra("modern",true);setup();}
 void setup(){
  MOVE_CHAPTER_TITLE_ABOVE_TIMESTAMP.v=mode!=0; SWAP_CHAPTER_TITLE_QUICK_ACTIONS.v=mode==4;
  CHAPTER_TITLE_LANDSCAPE_POSITION.v=mode==1?LandscapePosition.PORTRAIT_ONLY:mode>=3?LandscapePosition.BESIDE_ACTIONS:LandscapePosition.ABOVE_TIME;
  root=new FrameLayout(this);root.setBackgroundColor(0xff181b21);
  media=new VideoView(this);
  FrameLayout.LayoutParams videoParams=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER);
  root.addView(media,videoParams);
  media.setVideoURI(android.net.Uri.parse("android.resource://"+getPackageName()+"/"+R.raw.test_clip));
  media.setOnPreparedListener(mp->{mp.setLooping(true);media.start();});
  TextView note=label("OFFLINE FIXTURE • SYNTHETIC VIDEO");
  note.setTextSize(14); note.setTextColor(0xffb9c3d0);
  FrameLayout.LayoutParams noteParams=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);noteParams.topMargin=32;root.addView(note,noteParams);
  TextView details=label("Long chapter title • "+(mode==4?"Swap":mode==3?"Beside actions":"Above time"));details.setTextSize(16);details.setTextColor(0xffc9d0d8);FrameLayout.LayoutParams dp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);root.addView(details,dp);
  String name=modern?"youtube_video_exploder_controls_bottom_ui_container":"youtube_controls_bottom_ui_container";
  bottom=(ViewGroup)LayoutInflater.from(yt).inflate(res(name,"layout"),root,false);
  root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  row=find("time_bar_chapter_title_container");
  time=find("timestamps_container"); time.setVisibility(0);time.setOnClickListener(v->times++);
  for(String key:new String[]{"time_bar_current_time","time_bar_total_time"}){
   TextView v=find(key); if(v!=null){v.setVisibility(0);v.setText(key.contains("current")?"0:45":" / 8:00");}
  }
  ViewStub fs=find("youtube_controls_fullscreen_button_stub");if(fs!=null)fs.inflate();
  fullscreen=find("bottom_end_container");fullscreen.setVisibility(0);fullscreen.addView(label("Player   [ ]"),100,48);
  title=find("time_bar_chapter_title");title.setVisibility(0);title.setText("Understanding asynchronous programming, handling background tasks, and managing application state");title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setMaxWidth(150);title.setOnClickListener(v->clicks++);
  outer=find("quick_actions_container");outer.setVisibility(0);
  actions=find("quick_actions_element_container");
  LinearLayout strip=new LinearLayout(this);actions.addView(strip,-1,48);
  for(String button:new String[]{"Like","Dislike","Share","Save"})strip.addView(label(button),76,48);
  like=(TextView)strip.getChildAt(0);
  for(int i=0;i<4;i++){ final int idx=i;strip.getChildAt(i).setOnClickListener(v->{hits[idx]++;if(idx==0)likes++;});}
  log("layout="+name+" row="+row.getClass().getName()+" anchor="+(bottom.findViewWithTag("morphe_chapter_title_above_anchor")!=null));
  setContentView(root);MoveChapterTitlePatch.moveChapterTitle(title);MoveChapterTitlePatch.moveChapterTitle(title);
  step=0;tries=0;lengthIndex=0;setRequestedOrientation(1);setLength();h.postDelayed(this::check,2500);
 }
 android.graphics.Rect rect(View v){android.graphics.Rect r=new android.graphics.Rect();v.getGlobalVisibleRect(r);return r;}
 void press(View v){android.graphics.Rect r=rect(v);pressAt(r.centerX(),r.centerY());} void pressAt(int x,int y){long n=SystemClock.uptimeMillis();for(int a:new int[]{0,1}){MotionEvent e=MotionEvent.obtain(n,n+a*40,a,x,y,0);dispatchTouchEvent(e);e.recycle();}}
 void setLength(){
  int len=lengths[lengthIndex];
  String prefix="Chapter "+len+": ";
  String phrase="Testing unusually long chapter titles without covering the video time, playback controls or action buttons. ";
  StringBuilder b=new StringBuilder(prefix);while(b.length()<len)b.append(phrase);
  title.setText(b.substring(0,len));
 }
 void check(){
  boolean land=step==1;
  if((getResources().getConfiguration().orientation==2)!=land||root.getWidth()==0||root.isLayoutRequested()||((root.getWidth()>root.getHeight())!=land)){if(++tries<80){h.postDelayed(this::check,400);return;}log("FAIL timeout");return;}
  tries=0;var c=rect(title);var t=rect(time);var a=rect(actions);var f=rect(fullscreen);
  boolean original=mode==0||land&&mode==1,beside=land&&mode==3,swap=land&&mode==4;
  boolean ok=!c.isEmpty()&&(original?c.left>=t.right-16&&c.right<=f.left&&c.bottom>t.top:beside?c.left>=a.right&&a.contains(a.centerX(),c.centerY()):swap?a.left>=t.right&&a.right<=f.left&&a.top<f.bottom&&a.bottom>f.top&&c.top>=t.bottom:c.bottom<=t.top);
  int old=clicks,prev=likes,before=times;int[] oldhits=hits.clone();
  press(title);press(time);pressAt(t.right-1,t.centerY());
  for(int i=0;i<4;i++)press(((ViewGroup)like.getParent()).getChildAt(i));
  boolean geometry=ok; final int startMedia=media.getCurrentPosition();
  h.postDelayed(()->{
  boolean passed=geometry&&clicks==old+1&&likes==prev+1;
  passed &= times==before+2;
  for(int i=0;i<4;i++)passed &= hits[i]-oldhits[i]==1;
  int endMedia=media.getCurrentPosition();
  boolean videoAdvances=media.isPlaying()&&(endMedia!=startMedia);
  boolean textFitsBounds=title.getText().length()==lengths[lengthIndex]&&c.width()<=root.getWidth()&&title.getLineCount()==1;
  passed &= textFitsBounds;
  if(passed)passes++;else failures++;
  log((passed?"PASS ":"FAIL ")+"len="+lengths[lengthIndex]+" land="+land+" title="+c+" time="+t+" buttons="+a+" fullscreen="+f+" taps="+(clicks-old)+","+(times-before)+","+(likes-prev)+" actionHits="+java.util.Arrays.toString(hits)+" video="+startMedia+"->"+endMedia+" advancing="+videoAdvances+" textBound="+textFitsBounds);
  if(++lengthIndex<lengths.length){setLength();h.postDelayed(this::check,600);return;}
  lengthIndex=0;setLength();
  if(step==0){step=1;setRequestedOrientation(0);h.postDelayed(this::check,1400);return;}
  media.stopPlayback();
  if(++mode==5){if(!modern){log("DONE pass="+passes+" fail="+failures);return;}mode=0;modern=false;}
  h.postDelayed(this::setup,300);
  },400);
 }
}
