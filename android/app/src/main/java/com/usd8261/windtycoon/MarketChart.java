package com.usd8261.windtycoon;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.List;
public class MarketChart extends View {
    private final List<Float> prices; private final Paint p=new Paint(3);
    public MarketChart(Context c,List<Float> values){super(c);prices=values;setContentDescription("История тарифов электроэнергии");}
    protected void onDraw(Canvas c){
        float d=getResources().getDisplayMetrics().density;
        p.setColor(0xFF142237);c.drawRoundRect(0,0,getWidth(),getHeight(),16*d,16*d,p);
        p.setColor(0xFFACBDD4);p.setTextSize(13*d);c.drawText("История тарифа • $/кВт⋅ч",14*d,26*d,p);
        if(prices.size()<2){c.drawText("Данные появятся по ходу игры",14*d,58*d,p);return;}
        float max=.1f;for(float v:prices)max=Math.max(max,v);
        Path line=new Path();for(int i=0;i<prices.size();i++){float x=14*d+i*(getWidth()-28*d)/(prices.size()-1),y=getHeight()-16*d-prices.get(i)/max*(getHeight()-58*d);if(i==0)line.moveTo(x,y);else line.lineTo(x,y);}
        p.setColor(0xFF63DFC9);p.setStrokeWidth(2*d);p.setStyle(Paint.Style.STROKE);c.drawPath(line,p);p.setStyle(Paint.Style.FILL);
    }
}
