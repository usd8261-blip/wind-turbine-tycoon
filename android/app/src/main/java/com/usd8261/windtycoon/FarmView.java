package com.usd8261.windtycoon;
import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Scales the park in density-independent units; controls remain native accessible widgets. */
public class FarmView extends View {
    interface Selection { void select(int row,int col); }
    private final GameEngine game;
    private final Selection selection;
    private final Paint p=new Paint(3);
    int selectedRow,selectedCol;
    FarmView(Context c,GameEngine g,Selection s){super(c);game=g;selection=s;setContentDescription("Карта ветропарка, 15 участков. Нажмите на участок.");}
    private void color(int c){p.setShader(null);p.setColor(c);p.setStyle(Paint.Style.FILL);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float scale=getWidth()/360f;c.save();c.scale(scale,scale);
        float height=getHeight()/scale,cellH=(height-58)/GameEngine.GRID_ROWS;
        boolean night=game.timeOfDay<.2f||game.timeOfDay>.8f;
        color(night?0xFF101D32:0xFF274B66);c.drawRoundRect(0,0,360,height,18,18,p);
        color(0xFFEAF2FF);p.setTextSize(13);p.setTypeface(Typeface.DEFAULT_BOLD);c.drawText(game.currentBiome.title,14,24,p);
        color(0xFFB7CFDE);p.setTextSize(10);c.drawText(game.currentSeason.title+"  •  "+game.weather,14,42,p);
        c.save();c.translate(0,54);
        for(int r=0;r<GameEngine.GRID_ROWS;r++)for(int col=0;col<3;col++){
            float x=col*120+5,y=r*cellH+3,w=110,h=cellH-6;
            color(game.currentBiome==Biome.OCEAN?0xFF193D53:game.currentBiome==Biome.PEAKS?0xFF354454:game.currentSeason==Season.WINTER?0xFF607987:0xFF24483F);
            c.drawRoundRect(x,y,x+w,y+h,12,12,p);
            if(r==selectedRow&&col==selectedCol){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(0xFF63DFC9);c.drawRoundRect(x,y,x+w,y+h,12,12,p);p.setStyle(Paint.Style.FILL);}
            TurbinePlot plot=game.plots[r][col];
            if(plot.isEmpty()){color(0xFF9BB7B7);p.setTextSize(24);c.drawText("+",x+47,y+h*.55f,p);p.setTextSize(9);c.drawText("Участок "+(r+1)+" / "+(col+1),x+20,y+h-10,p);continue;}
            c.save();c.translate(x+w/2,y+h-15);
            float unit=Math.min(w/110,h/105);c.scale(unit,unit);drawTower(c,plot,night);c.restore();
            color(0xFF122237);c.drawRoundRect(x+10,y+h-9,x+w-10,y+h-5,2,2,p);
            color(plot.condition>30?0xFF63DFC9:0xFFFF7A72);c.drawRoundRect(x+10,y+h-9,x+10+(w-20)*Math.max(0,plot.condition)/100,y+h-5,2,2,p);
            color(0xFFDCE9F5);p.setTextSize(9);c.drawText("Lv."+plot.level,x+7,y+13,p);
            if(plot.isBurning||plot.isBroken){color(0xFFFF8B72);p.setTextSize(10);c.drawText(plot.isBurning?"ПОЖАР":"РЕМОНТ",x+35,y+13,p);}
        }
        c.restore();c.restore();
        if(isAttachedToWindow())postInvalidateDelayed(33);
    }
    private void drawTower(Canvas c,TurbinePlot plot,boolean night){
        int accent=game.skin==1?0xFF42F5DC:game.skin==2?0xFFFFDA68:game.skin==3?0xFFF0A34D:plot.type.color;
        int light=game.skin==1?0xFF4D647D:game.skin==2?0xFFFFD96B:game.skin==3?0xFFD49D63:night?0xFFADBFCD:0xFFF0F6FA;
        int dark=game.skin==2?0xFF997025:game.skin==3?0xFF68482F:0xFF50677B;
        color(0x4408111E);c.drawOval(-24,-3,34,8,p);
        color(dark);c.drawRoundRect(-18,-8,18,2,3,3,p);
        color(light);c.drawOval(-18,-11,18,-2,p);
        if(plot.type==TurbineType.OFFSHORE||game.currentBiome==Biome.OCEAN){color(0xFFF1B84A);c.drawRoundRect(-23,-4,23,0,2,2,p);}
        if(plot.type==TurbineType.HYBRID){for(int side:new int[]{-1,1}){color(0xFF246391);c.drawRoundRect(side*27-10,-20,side*27+10,-8,2,2,p);color(0xFF80BDDC);p.setStrokeWidth(1);c.drawLine(side*27,-20,side*27,-8,p);c.drawLine(side*27-10,-14,side*27+10,-14,p);}}
        Path tower=new Path();tower.moveTo(-6,-6);tower.lineTo(6,-6);tower.lineTo(2,-65);tower.lineTo(-2,-65);tower.close();
        p.setShader(new LinearGradient(-6,0,6,0,new int[]{dark,light,light,dark},new float[]{0,.35f,.65f,1},Shader.TileMode.CLAMP));c.drawPath(tower,p);p.setShader(null);
        if(plot.type==TurbineType.MOUNTAIN_GIANT||plot.type==TurbineType.STORM_TITAN){color(dark);p.setStrokeWidth(2);c.drawLine(-14,-6,-2,-54,p);c.drawLine(14,-6,2,-54,p);c.drawLine(-10,-25,7,-42,p);c.drawLine(10,-25,-7,-42,p);}
        color(accent);p.setStrokeWidth(1);c.drawLine(-1,-10,-1,-50,p);
        if(plot.type==TurbineType.QUANTUM_VAWT){
            for(int side=0;side<3;side++){Path ribbon=new Path();for(int i=0;i<=24;i++){float t=i/24f;float x=(float)Math.sin(Math.toRadians(plot.bladeAngle)+side*Math.PI*2/3+t*Math.PI)*18;float y=-85+t*52;if(i==0)ribbon.moveTo(x,y);else ribbon.lineTo(x,y);}color(dark);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(6);c.drawPath(ribbon,p);p.setColor(accent);p.setStrokeWidth(3);c.drawPath(ribbon,p);p.setStyle(Paint.Style.FILL);}
            color(light);c.drawOval(-20,-88,20,-82,p);c.drawOval(-20,-36,20,-30,p);return;
        }
        p.setShader(new LinearGradient(0,-72,0,-58,light,dark,Shader.TileMode.CLAMP));c.drawRoundRect(-9,-72,18,-58,7,7,p);p.setShader(null);
        color(accent);c.drawRoundRect(6,-70,14,-67,2,2,p);
        color(0xFFFF7B6B);c.drawCircle(9,-75,1.8f,p);
        c.save();c.translate(-3,-65);c.rotate(plot.bladeAngle);
        float radius=27+Math.min(7,plot.type.ordinal())*1.5f;
        for(int i=0;i<3;i++){c.rotate(120);Path blade=new Path();blade.moveTo(-1,-3);blade.cubicTo(-6,-radius*.3f,-5,-radius*.6f,2,-radius);blade.quadTo(4,-radius,3,-radius*.8f);blade.quadTo(2,-radius*.3f,2,-3);blade.close();p.setShader(new LinearGradient(-4,0,4,0,light,dark,Shader.TileMode.CLAMP));c.drawPath(blade,p);p.setShader(null);c.save();c.clipPath(blade);color(accent);c.drawRect(-6,-radius+4,7,-radius+7,p);c.restore();}
        color(light);c.drawCircle(0,0,5,p);color(accent);c.drawCircle(0,0,2,p);c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e){if(e.getAction()==MotionEvent.ACTION_UP){float scale=getWidth()/360f,y=e.getY()/scale-54;int r=(int)(y/((getHeight()/scale-58)/GameEngine.GRID_ROWS)),col=(int)(e.getX()/getWidth()*3);if(y>=0&&r>=0&&r<GameEngine.GRID_ROWS&&col>=0&&col<3){performClick();selection.select(r,col);}return true;}return true;}
    @Override public boolean performClick(){super.performClick();return true;}
}
