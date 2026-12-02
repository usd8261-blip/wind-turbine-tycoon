package com.usd8261.windtycoon;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Phone-first shell: native scrollable controls, a live farm, isolated scenario sessions. */
public class MainActivity extends Activity {
    private GameEngine campaign, game;
    private SoundManager sound;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private LinearLayout root, content, nav;
    private TextView hud;
    private ScrollView scroll;
    private FarmView farm;
    private String tab = "Парк";
    private int row, col, challenge = -1;
    private double elapsed, progress;
    private boolean touching;
    private final int[] limits={60,180,300};
    private final double[] scenarioRewards={3000,2500,5000};
    private final boolean[] researchBackup = new boolean[ResearchItem.values().length];
    private final String[] scenarios = {"Штормовой рубеж", "Городской блэкаут", "Первый доход"};
    private final String[] taskNames = {"Расширение парка", "Чистая энергия", "Заказ мэрии", "Сервисная команда"};
    private final double[] taskGoals = {3, 5, 1, 1}, rewards = {1000, 500, 1500, 600};
    private final Runnable tick = new Runnable() {
        public void run() {
            if(challenge==0)game.windSpeed=18;
            double before = game.balance;
            game.update();
            if (challenge >= 0) {
                elapsed += game.lastDelta;
                if (challenge == 0) { game.windSpeed = 19; if (game.getTotalOutputKW() >= 100) progress += game.lastDelta; }
                if (challenge == 1) progress = game.totalEnergyGenerated;
                if (challenge == 2) progress += Math.max(0, game.balance - before);
                double target = challenge == 0 ? 60 : challenge == 1 ? 3 : 9000;
                if (progress >= target) finishChallenge(true);
                else if (elapsed >= limits[challenge] || count(game) == 0) finishChallenge(false);
            }
            updateHud();
            if (farm != null) farm.invalidate();
            if (++ticks % 200 == 0) campaign.saveState();
            if (ticks % 20 == 0 && !touching) { int sy=scroll.getScrollY(); render(); scroll.post(()->scroll.scrollTo(0,sy)); }
            clock.postDelayed(this, 100);
        }
    };
    private int ticks;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0B1220); getWindow().setNavigationBarColor(0xFF101B2D);
        sound = new SoundManager(this); campaign = new GameEngine(this, sound); game = campaign;
        buildShell();
    }
    private int dp(float v) { return (int)(getResources().getDisplayMetrics().density * v + .5f); }
    private GradientDrawable bg(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); t.setPadding(0,dp(5),0,dp(5)); return t;
    }
    private void buildShell() {
        root = new LinearLayout(this); root.setOrientation(1); root.setBackgroundColor(0xFF0B1220); root.setFitsSystemWindows(true);
        LinearLayout top = new LinearLayout(this); top.setPadding(dp(18),dp(10),dp(18),0); top.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = text("WIND / TYCOON",20,0xFFEAF2FF); brand.setTypeface(null,Typeface.BOLD);
        top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        Button music = new Button(this); music.setText("♫"); music.setContentDescription("Настройки музыки"); music.setOnClickListener(v -> musicMenu()); top.addView(music,new LinearLayout.LayoutParams(dp(54),dp(48)));
        root.addView(top); hud = text("",14,0xFF63DFC9); hud.setPadding(dp(18),dp(8),dp(18),dp(10)); root.addView(hud);
        scroll = new ScrollView(this); scroll.setFillViewport(true);
        content = new LinearLayout(this); content.setOrientation(1); content.setPadding(dp(16),dp(4),dp(16),dp(20)); scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        HorizontalScrollView bar = new HorizontalScrollView(this); bar.setHorizontalScrollBarEnabled(false);
        nav = new LinearLayout(this); nav.setPadding(dp(8),dp(6),dp(8),dp(6)); bar.addView(nav);
        for (String name : new String[]{"Парк","Биржа","Наука","Испытания","Компания"}) {
            Button b = new Button(this); b.setText(name); b.setTextSize(13); b.setTextColor(0xFFEAF2FF); b.setBackground(bg(0xFF19283F,12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2,dp(50)); lp.setMargins(dp(3),0,dp(3),0); nav.addView(b,lp);
            b.setOnClickListener(v -> { tab=name; render(); scroll.smoothScrollTo(0,0); });
        }
        root.addView(bar); setContentView(root); render(); updateHud();
    }
    private LinearLayout card(String title, String detail) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(1); c.setPadding(dp(16),dp(12),dp(16),dp(12)); c.setBackground(bg(0xFF142237,18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(6),0,dp(6)); content.addView(c,lp);
        TextView h=text(title,18,0xFFF0F5FF); h.setTypeface(null,Typeface.BOLD); c.addView(h);
        if (!detail.isEmpty()) c.addView(text(detail,14,0xFFACBDD4)); return c;
    }
    private void button(LinearLayout parent, String label, boolean enabled, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextColor(enabled?0xFF092426:0xFF8594A9); b.setTextSize(14); b.setMinHeight(dp(50));
        b.setBackground(bg(enabled?0xFF63DFC9:0xFF243247,12)); b.setEnabled(enabled);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(7),0,dp(3)); parent.addView(b,lp);
        b.setOnClickListener(v -> { action.run(); game.saveState(); render(); updateHud(); });
    }
    private String money(double v) { return String.format(Locale.US,"$%,.0f",v); }
    private int count(GameEngine e) { int n=0; for(Biome b:Biome.values()) n+=e.countTurbinesInBiome(b); return n; }
    private void updateHud() {
        hud.setText(money(game.balance)+"   •   "+String.format(Locale.US,"%,.0f кВт   /   +$%,.1f/с",game.getTotalOutputKW(),game.getIncomePerSecond())+"\n"+game.currentBiome.title+"  •  "+String.format(Locale.US,"%.1f м/с",game.windSpeed)+(challenge>=0?"  •  "+(limits[challenge]-(int)elapsed)+" сек":""));
    }
    private void render() {
        farm = null; content.removeAllViews();
        switch(tab) { case "Парк": park(); break; case "Биржа": market(); break; case "Наука": science(); break; case "Испытания": challenges(); break; default: company(); }
    }
    private void park() {
        if(challenge>=0) button(card(scenarios[challenge],"Испытание идёт отдельно от кампании"),"Завершить забег",true,()->finishChallenge(false));
        LinearLayout location=card("Ваш ветропарк","Нажмите на участок, чтобы построить или обслужить башню.");
        for(Biome b:Biome.values()) button(location,b.title+(game.unlockedBiomes[b.ordinal()]?"":" • "+money(b.unlockCost)),challenge<0,()->game.selectBiome(b));
        farm = new FarmView(this,game,(r,c)->{row=r;col=c; game.tapTurbine(r,c,0,0); render();}); farm.selectedRow=row; farm.selectedCol=col;
        content.addView(farm,new LinearLayout.LayoutParams(-1,dp(530)));
        TurbinePlot p=game.plots[row][col];
        LinearLayout selected=card("Участок "+(row+1)+" / "+(col+1),p.isEmpty()?"Свободен":p.type.title+" • Lv."+p.level+" • "+(int)p.condition+"% прочности");
        for(TurbineType type:TurbineType.values()) {
            double cost=p.isEmpty()?type.baseCost:type.baseCost-p.type.baseCost;
            if(p.isEmpty() || type.ordinal()>p.type.ordinal()) button(selected,type.title+" • "+money(cost)+"\n"+type.description,game.balance>=cost,()->{
                if(p.isEmpty()) game.buildTurbine(row,col,type);
                else {game.balance-=cost;p.type=type;p.level=1;p.repair();sound.playSound("evolve");}
            });
        }
        if(!p.isEmpty()) {
            button(selected,"Ремонт • "+money(p.getRepairCost()),game.balance>=p.getRepairCost(),()->game.repairTurbine(row,col));
            button(selected,"Форсировать • "+money(p.getUpgradeCost()),game.balance>=p.getUpgradeCost() && p.level<10,()->game.upgradeTurbine(row,col));
            button(selected,"Снести • возврат "+money(p.type.baseCost*.5),true,()->{game.balance+=p.type.baseCost*.5;p.type=null;});
        }
        LinearLayout service=card("Обслуживание","Инженеры ремонтируют станции во всех локациях. Зарплата: $1/с за инженера.");
        button(service,"Ремонт парка −15%",true,()->game.repairAllTurbines());
        button(service,"Потушить пожары",true,()->game.extinguishAllFires());
        button(service,game.hasInsurance?"Отменить страховку":"Страховка • $10 за игровой месяц",true,()->game.hasInsurance=!game.hasInsurance);
        double hire=250*(game.engineersCount+1);
        button(service,"Нанять инженера • "+money(hire),game.balance>=hire,()->{game.balance-=hire;game.engineersCount++;});
    }
    private void market() {
        LinearLayout c=card("Энергетическая биржа",String.format(Locale.US,"Тариф $%.2f/кВт⋅ч\nАккумулятор: %.1f / %.0f кВт⋅ч",game.marketPrice,game.batteryCharge,game.batteryCapacity));
        button(c,"Увеличить батарею на 400 кВт⋅ч • $2 500",game.balance>=2500,()->{game.balance-=2500;game.batteryCapacity+=400;});
        button(c,"Продать накопленную энергию",game.batteryCharge>0,()->{game.balance+=game.batteryCharge*game.marketPrice;game.batteryCharge=0;});
        Contract k=game.currentContract; if(k!=null) card("Контракт города • "+k.title,k.completed?"Выполнен":String.format(Locale.US,"Нужно %.0f кВт • %.0f сек\nНаграда %s",k.targetKW,k.remainingSeconds,money(k.reward)));
        c=card("Водород и мегапроекты",String.format(Locale.US,"H₂: %.1f кг • Углеродные кредиты: %d",game.hydrogenStored,game.carbonCredits));
        button(c,"Продать водород",game.techHydrogenUnlocked && game.hydrogenStored>0,()->game.sellHydrogen());
                String[] policyIds={"TARIFF","DURABILITY","SCIENCE","BATTERY"};
        String[] policyNames={"Зелёный тариф • 50 CC", "Эконадёжность • 40 CC", "Научный грант • 60 CC", "Энергорезерв • 80 CC"};
        for(int i=0;i<4;i++){final String id=policyIds[i];button(c,policyNames[i],challenge<0,()->{if(!game.buyPolicy(id))Toast.makeText(this,"Политика уже принята или недостаточно кредитов",0).show();});}
        content.addView(new MarketChart(this,game.priceHistory),new LinearLayout.LayoutParams(-1,dp(140)));
    }
    private void science() {
        LinearLayout lab=card("Технологии ПК", "Улучшения действуют на весь парк");
        button(lab,"Аэродинамика Lv."+game.aeroLevel+" / 3 • "+(20*(game.aeroLevel+1))+" SP",game.aeroLevel<3 && game.sciencePoints>=20*(game.aeroLevel+1) && challenge<0,()->game.researchLevel(true));
        button(lab,"Углепластик Lv."+game.carbonLevel+" / 3 • "+(20*(game.carbonLevel+1))+" SP",game.carbonLevel<3 && game.sciencePoints>=20*(game.carbonLevel+1) && challenge<0,()->game.researchLevel(false));
        button(lab,game.lightningRod?"Громоотвод установлен":"Громоотвод • 60 SP",!game.lightningRod && game.sciencePoints>=60 && challenge<0,()->game.protection(true));
        button(lab,game.stormRadar?"Радар установлен":"Радар торнадо • 60 SP",!game.stormRadar && game.sciencePoints>=60 && challenge<0,()->game.protection(false));
        button(lab,"Произвести ремонтный дрон •  000",ResearchItem.AUTO_DRONES.unlocked && game.balance>=3000,()->{game.balance-=3000;game.drones++;});
        card("Лаборатория",String.format(Locale.US,"%.1f очков науки",game.sciencePoints));
        for(ResearchItem item:ResearchItem.values()) button(card(item.title,item.description),item.unlocked?"Изучено":item.costSP+" SP",!item.unlocked && game.sciencePoints>=item.costSP && challenge<0,()->game.unlockResearch(item));
    }
    private double taskProgress(int i) {return i==0?count(campaign):i==1?campaign.totalEnergyGenerated:i==2?campaign.contractsCompleted:campaign.engineersCount;}
    private void challenges() {
        if(challenge>=0) {
            LinearLayout c=card(scenarios[challenge],String.format(Locale.US,"Прогресс %.1f • осталось %d сек",progress,limits[challenge]-(int)elapsed));
            button(c,"Вернуться в кампанию",true,()->finishChallenge(false)); return;
        }
        String[] desc={"Удержите 100 кВт выработки в шторм в течение 60 секунд.","Восстановите парк и выработайте 3 кВт⋅ч.","Заработайте $9 000 за забег."};
        for(int i=0;i<3;i++){final int id=i;button(card(scenarios[i],desc[i]+"\nЛимит: "+limits[i]+" сек. Награда: "+money(scenarioRewards[i])),"Начать сценарий",true,()->startChallenge(id));}
        card("Задания кампании","Награды выдаются один раз и сохраняются между запусками.");
        for(int i=0;i<4;i++){final int id=i;boolean done=getPreferences(0).getBoolean("task"+i,false); double v=taskProgress(i);
            LinearLayout c=card(taskNames[i],String.format(Locale.US,"%.1f / %.1f • %s",v,taskGoals[i],money(rewards[i])));
            button(c,done?"Награда получена":"Забрать награду",!done && v>=taskGoals[i],()->{campaign.balance+=rewards[id];getPreferences(0).edit().putBoolean("task"+id,true).apply();campaign.saveState();});
        }
    }
    private void startChallenge(int id) {
        campaign.saveState(); for(ResearchItem r:ResearchItem.values()){researchBackup[r.ordinal()]=r.unlocked;}
        game=new GameEngine(this,sound,true); challenge=id; elapsed=progress=0; game.balance=id==0?9000:id==1?3500:6000;
        for(TurbinePlot[] rr:game.plots) for(TurbinePlot p:rr) p.type=null;
        game.plots[0][0].type=id==0?TurbineType.GIANT:TurbineType.MEDIUM;
        game.plots[1][1].type=id==0?TurbineType.GIANT:TurbineType.SMALL;
        if(id==1){game.plots[0][0].condition=20;game.windSpeed=8;}
        game.resetClock(); tab="Парк";
    }
    private void finishChallenge(boolean won) {
        int id=challenge;if(id<0)return;
        for(ResearchItem r:ResearchItem.values()) r.unlocked=researchBackup[r.ordinal()];
        game=campaign; game.resetClock(); challenge=-1;
        if(won && !getPreferences(0).getBoolean("scenario"+id,false)){campaign.balance+=scenarioRewards[id];getPreferences(0).edit().putBoolean("scenario"+id,true).apply();}
        campaign.saveState(); new AlertDialog.Builder(this).setTitle(won?"Испытание пройдено":"Забег окончен").setMessage("Вы вернулись в свою кампанию.").setPositiveButton("Продолжить",null).show();render();
    }
    private void company() {
        LinearLayout c=card("Компания",String.format(Locale.US,"Престиж %d • доход ×%.1f\nВыработано %.1f кВт⋅ч",campaign.prestigeCount,campaign.prestigeMultiplier,campaign.totalEnergyGenerated));
        button(c,"IPO • $100 000 и 6 башен",challenge<0 && campaign.balance>=100000 && count(campaign)>=6,()->new AlertDialog.Builder(this).setTitle("Продать компанию?").setMessage("Парк будет сброшен. Постоянный множитель дохода увеличится на 50%.").setPositiveButton("IPO",(d,w)->{campaign.triggerPrestige();render();}).setNegativeButton("Отмена",null).show());
        String[] skins={"Классика","Киберпанк","Золото","Стимпанк"};
        for(int i=0;i<skins.length;i++){final int id=i;button(c,"Стиль башен: "+skins[i],true,()->game.skin=id);}
        button(c,"Сохранить кампанию",true,()->{campaign.saveState();Toast.makeText(this,"Кампания сохранена",0).show();});
        button(c,"Экспорт сохранения",challenge<0,()->{((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Wind Tycoon",campaign.exportSaveCode()));Toast.makeText(this,"Скопировано",0).show();});
        button(c,"Импорт сохранения",challenge<0,()->{EditText input=new EditText(this);new AlertDialog.Builder(this).setTitle("Код сохранения").setView(input).setPositiveButton("Импорт",(d,w)->{Toast.makeText(this,campaign.importSaveCode(input.getText().toString())?"Загружено":"Неверный код",0).show();render();}).setNegativeButton("Отмена",null).show();});
        card("Достижения • "+campaign.achievements.size()+" / 8",android.text.TextUtils.join("\n",campaign.achievements));
        LinearLayout log=card("Центр событий",""); for(String event:game.eventLog) log.addView(text(event,14,0xFFACBDD4));
    }
    private void musicMenu() {
        new AlertDialog.Builder(this).setTitle("Музыка").setItems(new String[]{sound.isSoundEnabled()?"Выключить звук":"Включить звук","Следующий трек: "+sound.trackName()},(d,w)->{if(w==0)sound.toggleSound();else sound.nextTrack();}).show();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){ if(event.getAction()==MotionEvent.ACTION_DOWN)touching=true; if(event.getAction()==MotionEvent.ACTION_UP||event.getAction()==MotionEvent.ACTION_CANCEL)touching=false; return super.dispatchTouchEvent(event); }
    @Override protected void onResume(){super.onResume();if(game!=null){game.resetClock();clock.post(tick);}if(sound!=null)sound.startMusic();}
    @Override protected void onPause(){clock.removeCallbacks(tick);if(sound!=null)sound.pauseMusic();if(campaign!=null)campaign.saveState();super.onPause();}
    @Override protected void onDestroy(){clock.removeCallbacksAndMessages(null);if(challenge>=0)for(ResearchItem r:ResearchItem.values())r.unlocked=researchBackup[r.ordinal()];if(sound!=null)sound.release();super.onDestroy();}
}
