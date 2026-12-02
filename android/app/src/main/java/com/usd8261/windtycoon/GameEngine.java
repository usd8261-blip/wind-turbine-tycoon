package com.usd8261.windtycoon;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class GameEngine {
    public static final int GRID_ROWS = 5;
    public static final int GRID_COLS = 3;

    public static class FloatingText {
        public float x, y;
        public String text;
        public int color;
        public float alpha = 1.0f;
        public float vy = -2.5f;

        public FloatingText(float x, float y, String text, int color) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
        }

        public boolean update() {
            y += vy;
            alpha -= 0.025f;
            return alpha > 0;
        }
    }

    public final Map<Biome, TurbinePlot[][]> biomePlots = new EnumMap<>(Biome.class);
    public TurbinePlot[][] plots;
    public double balance = 1200.0;
    public float windSpeed = 8.5f;
    public String weather = "Бриз";
    public String weatherForecast = "Свежий ветер";
    public int forecastSeconds = 45;
    public float timeOfDay = 0.35f; // 0..1 (0=night, 0.25=sunrise, 0.5=noon, 0.75=sunset)

    public float batteryCapacity = 0.0f;
    public float batteryCharge = 0.0f;
    public float marketPrice = 0.32f; // $/kWh
    public float marketDemand = 1.0f;

    // Green Hydrogen & Mega-Projects
    public float hydrogenStored = 0.0f;
    public float hydrogenCapacity = 500.0f;
    public boolean techHydrogenUnlocked = false;
    public boolean techOrbitalLink = false;

    // ESG Carbon Credits & City Policies
    public int carbonCredits = 0;
    public float carbonAccumulator = 0.0f;
    public boolean policyGreenTariff = false;
    public boolean policyDurability = false;
    public boolean policyScience = false;
    public boolean policyBattery = false;

    public double totalEnergyGenerated; public int contractsCompleted; public int engineersCount; public int skin;
    public float sciencePoints = 0.0f;
    public int prestigeCount = 0;
    public double prestigeMultiplier = 1.0;

    public boolean hasTechSupport = false;
    public boolean hasInsurance = false;

    // Biomes & Seasons
    public Biome currentBiome = Biome.VALLEY;
    public final boolean[] unlockedBiomes = new boolean[Biome.values().length];
    public Season currentSeason = Season.SPRING;
    public float seasonTimer = 0.0f;

    public Contract currentContract = null;
    public final List<FloatingText> floatingTexts = new ArrayList<>();
    public final List<String> eventLog = new ArrayList<>();

    private final Context context;
    private final SoundManager sound;
    private float forecastClock;
    private long lastTickTime = System.currentTimeMillis();

    public int aeroLevel, carbonLevel, drones, combo;
    public boolean lightningRod, stormRadar;
    public float summitSeconds, eventClock = 30, comboSeconds;
    public final java.util.Set<String> achievements = new java.util.HashSet<>();
    public final java.util.List<Float> priceHistory = new java.util.ArrayList<>();
    private float historyClock;
    public float lastDelta;
    private boolean sandbox;
    public boolean researchLevel(boolean aero) {
        int level = aero ? aeroLevel : carbonLevel;
        int cost = 20 * (level + 1);
        if (level >= 3 || sciencePoints < cost) return false;
        sciencePoints -= cost; if (aero) aeroLevel++; else carbonLevel++;
        return true;
    }
    public boolean protection(boolean lightning) {
        if (sciencePoints < 60 || (lightning ? lightningRod : stormRadar)) return false;
        sciencePoints -= 60; if (lightning) lightningRod = true; else stormRadar = true; return true;
    }
    private void award(String id, boolean ready, double reward) {
        if (!sandbox && ready && achievements.add(id)) { balance += reward; addLog("Достижение: " + id + " • +$" + (int)reward); }
    }
    private void worldTick(float dt) {
        if (comboSeconds > 0) comboSeconds -= dt; else combo = 0;
        summitSeconds = Math.max(0, summitSeconds - dt);
        historyClock += dt;
        if (historyClock >= 8) { historyClock = 0; priceHistory.add(marketPrice); if (priceHistory.size()>40) priceHistory.remove(0); }
        if (drones > 0) for (TurbinePlot[][] bp : biomePlots.values()) for (TurbinePlot[] row : bp) for (TurbinePlot p : row) {
            if (!p.isEmpty() && p.condition < 100) { p.condition = Math.min(100, p.condition + drones * dt * .3f); p.isBurning = false; if (p.condition > 5) p.isBroken=false; }
        }
        if (sandbox) return;
        eventClock -= dt;
        if (eventClock <= 0) {
            eventClock = 35 + (float)Math.random() * 35;
            int event = (int)(Math.random()*4);
            if (event == 0) { summitSeconds = 25; addLog("Климатический саммит: доход ×2 на 25 секунд"); }
            else if (event == 1) {
                if (lightningRod) { batteryCharge = Math.min(batteryCapacity, batteryCharge+350); balance += 1500; addLog("Громоотвод поглотил молнию: премия  500"); }
                else { damagePark(25); addLog("Гроза повредила станции. Изучите громоотвод."); }
            } else if (event == 2) {
                if (stormRadar) addLog("Радар остановил роторы перед торнадо: урон предотвращён");
                else {damagePark(40);addLog("Торнадо над парком! Изучите радар для защиты.");}
            } else {marketPrice = .75f; addLog("Пиковый спрос на бирже: выгодное время продать энергию");}
        }
        int n=0; for(Biome b:Biome.values()) n+=countTurbinesInBiome(b);
        award("Первая станция",n>=1,300); award("Развитие парка",n>=6,1000);
        award("Чистая энергия",totalEnergyGenerated>=100,1500); award("Мегаватт",getTotalOutputKW()>=1000,2000);
        award("Городской поставщик",contractsCompleted>=5,2500); award("Научный центр",aeroLevel>=3,3000);
        award("Миллионер",balance>=1000000,5000); award("Выход на биржу",prestigeCount>0,2000);
    }
    private void damagePark(float amount) {
        for (TurbinePlot[] row : plots) for (TurbinePlot p : row) if (!p.isEmpty() && Math.random()<.3) {
            boolean intact = !p.isBroken; p.condition=Math.max(0,p.condition-amount); p.isBroken=p.condition<=0;
            if (hasInsurance && intact && p.isBroken) balance+=800;
        }
    }
    public GameEngine(Context context, SoundManager sound) { this(context, sound, false); }
    public GameEngine(Context context, SoundManager sound, boolean sandbox) {
        this.sandbox = sandbox;
        this.context = context;
        this.sound = sound;

        // Valley is unlocked by default
        unlockedBiomes[Biome.VALLEY.ordinal()] = true;

        // Initialize plots for each biome (4 rows x 3 cols = 12 slots per location)
        for (Biome b : Biome.values()) {
            TurbinePlot[][] bPlots = new TurbinePlot[GRID_ROWS][GRID_COLS];
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    bPlots[r][c] = new TurbinePlot(r, c);
                }
            }
            biomePlots.put(b, bPlots);
        }
        // Free starting small turbine in Valley
        biomePlots.get(Biome.VALLEY)[0][0].type = TurbineType.SMALL;
        biomePlots.get(Biome.VALLEY)[0][0].level = 1;
        plots = biomePlots.get(currentBiome);

        currentContract = Contract.generateRandom();
        addLog("Добро пожаловать в Wind Turbine Tycoon!");
        addLog("Построен стартовый Малый ветряк на участке [1,1]");

        if (!sandbox) loadState();
        if (!sandbox) checkOfflineProgress();
    }

    public void addLog(String message) {
        eventLog.add(0, message);
        if (eventLog.size() > 15) {
            eventLog.remove(eventLog.size() - 1);
        }
    }

    private void checkOfflineProgress() {
        try {
            SharedPreferences prefs = context.getSharedPreferences("WindTycoonPrefs", Context.MODE_PRIVATE);
            long lastSave = prefs.getLong("lastSaveTimestamp", 0);
            long now = System.currentTimeMillis();
            if (lastSave > 0 && now > lastSave) {
                long offlineSec = Math.min(12 * 3600, (now - lastSave) / 1000);
                if (offlineSec >= 20) {
                    double rate = getIncomePerSecond() * 0.75;
                    double gained = rate * offlineSec;
                    if (gained > 5.0) {
                        balance += gained;
                        int mins = (int) (offlineSec / 60);
                        addLog("💤 С возвращением! Офлайн доход: +$" + (int) gained + " (" + mins + " мин)");
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    public float getTotalOutputKW() {
        float aeroMult = (1 + aeroLevel * .15f) * (ResearchItem.BLADE_AERO.unlocked ? 1.2f : 1.0f);
        float total = 0.0f;
        for (Map.Entry<Biome, TurbinePlot[][]> entry : biomePlots.entrySet()) {
            Biome b = entry.getKey();
            TurbinePlot[][] bPlots = entry.getValue();
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    TurbinePlot p = bPlots[r][c];
                    float kw = p.getOutputKW(windSpeed * b.windModifier, aeroMult);
                    if (p.type == TurbineType.MOUNTAIN_GIANT && b == Biome.PEAKS) kw *= 1.25f;
                    if (p.type == TurbineType.STORM_TITAN && windSpeed > 15) kw *= 1.2f;
                    if (currentSeason == Season.SUMMER && p.type == TurbineType.HYBRID) {
                        kw *= 1.50f;
                    }
                    if (p.type == TurbineType.OFFSHORE && b == Biome.OCEAN) {
                        kw *= 1.50f;
                    }
                    total += kw;
                }
            }
        }
        if (techOrbitalLink) {
            total += 400.0f;
        }
        return total;
    }

    public double getIncomePerSecond() {
        float price = marketPrice * (ResearchItem.GENERATOR.unlocked ? 1.25f : 1.0f);
        if (policyGreenTariff) price *= 1.25f;
        if (currentSeason == Season.WINTER) price *= 1.35f;

        float aeroMult = (1 + aeroLevel * .15f) * (ResearchItem.BLADE_AERO.unlocked ? 1.2f : 1.0f);
        double totalIncome = 0.0;

        for (Map.Entry<Biome, TurbinePlot[][]> entry : biomePlots.entrySet()) {
            Biome b = entry.getKey();
            TurbinePlot[][] bPlots = entry.getValue();
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    TurbinePlot p = bPlots[r][c];
                    if (!p.isEmpty() && !p.isBroken && !p.isBurning) {
                        float kw = p.getOutputKW(windSpeed * b.windModifier, aeroMult);
                    if (p.type == TurbineType.MOUNTAIN_GIANT && b == Biome.PEAKS) kw *= 1.25f;
                    if (p.type == TurbineType.STORM_TITAN && windSpeed > 15) kw *= 1.2f;
                        if (currentSeason == Season.SUMMER && p.type == TurbineType.HYBRID) kw *= 1.50f;
                        if (p.type == TurbineType.OFFSHORE && b == Biome.OCEAN) kw *= 1.50f;

                        double[] baseIncome={4.8,18,68,210,560,1500,2700,4700};
                        double inc = (kw / p.type.baseKW * baseIncome[p.type.ordinal()] * price / .32) * prestigeMultiplier * b.incomeModifier * (summitSeconds > 0 ? 2 : 1);
                        totalIncome += inc;
                    }
                }
            }
        }

        if (techOrbitalLink) {
            totalIncome += (400.0f * price * 0.1) * prestigeMultiplier * currentBiome.incomeModifier;
        }

        if (hasTechSupport) {
            totalIncome = Math.max(0, totalIncome - 1.0);
        }
        return totalIncome;
    }

    public void resetClock() { lastTickTime = System.currentTimeMillis(); }
    public void update() {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.2f, (now - lastTickTime) / 1000.0f);
        lastTickTime = now; lastDelta = dt; worldTick(dt);

        // Day/Night progression (cycle takes 120 seconds)
        timeOfDay = (timeOfDay + dt / 120.0f) % 1.0f;

        // Seasons cycle (every 60 seconds)
        seasonTimer += dt;
        if (seasonTimer >= 60.0f) {
            seasonTimer = 0.0f;
            currentSeason = currentSeason.next(); if(hasInsurance) balance-=10;
            addLog("📅 Смена сезона: Наступила " + currentSeason.title + "! " + currentSeason.bonusDesc);
            sound.playSound("upgrade");
        }

        // Weather & Wind fluctuation
        if (Math.random() < 0.02) {
            float targetWind = windSpeed + (float) ((Math.random() - 0.5) * 2.0);
            targetWind *= currentBiome.windModifier * currentSeason.windMult;
            windSpeed = Math.max(1.5f, Math.min(26.0f, targetWind));

            if (windSpeed < 3.5f) weather = "Штиль";
            else if (windSpeed < 8.0f) weather = "Бриз";
            else if (windSpeed < 14.0f) weather = "Свежий ветер";
            else if (windSpeed < 19.0f) weather = "Сильный ветер";
            else weather = "Шторм";
        }

        // Forecast timer (Meteorologist)
        forecastClock += dt;
        if (forecastClock >= 1) { forecastSeconds--; forecastClock -= 1; }
        if (forecastSeconds <= 0) {
            forecastSeconds = 60;
            String[] weathers = {"Штиль", "Бриз", "Свежий ветер", "Сильный ветер", "Шторм"};
            weatherForecast = weathers[(int) (Math.random() * weathers.length)];
        }

        // Market Price fluctuation
        if (Math.random() < 0.03) {
            float base = 0.28f + (float) (Math.sin(timeOfDay * Math.PI * 2) * 0.12);
            float randomWalk = (float) ((Math.random() - 0.5) * 0.08);
            marketPrice = Math.max(0.12f, Math.min(0.85f, base + randomWalk));
            if (ResearchItem.AI_FORECAST.unlocked && Math.random() < 0.1) {
                marketPrice *= 1.35f;
            }
        }

        // AI-Broker auto trade during peak prices (>= $0.40)
        if (ResearchItem.AI_BROKER.unlocked && marketPrice >= 0.40f && Math.random() < 0.04) {
            double brokerGain = 45.0 * marketPrice * (1.0 + prestigeMultiplier * 0.2);
            balance += brokerGain;
            addLog("📈 AI-Брокер сбросил энергию на пике: +$" + (int) brokerGain);
            sound.playSound("coin");
        }

        // Update plots
        boolean autoDrones = ResearchItem.AUTO_DRONES.unlocked && drones > 0;
        float wearMultiplier = currentSeason.wearMult * (1 - carbonLevel * .25f);
        if (ResearchItem.CHIEF_MECHANIC.unlocked) {
            wearMultiplier *= 0.70f; // -30% wear
        }
        if (policyDurability) {
            wearMultiplier *= 0.70f; // ESG durability policy
        }

        for (Map.Entry<Biome, TurbinePlot[][]> entry : biomePlots.entrySet()) {
            Biome b = entry.getKey();
            TurbinePlot[][] bPlots = entry.getValue();
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    TurbinePlot p = bPlots[r][c];
                    boolean wasBroken = p.isBroken;
                    p.update(windSpeed * b.windModifier, autoDrones, hasTechSupport, wearMultiplier, dt);

                    // Chief Mechanic breakdown rescue
                    if (!wasBroken && p.isBroken && ResearchItem.CHIEF_MECHANIC.unlocked) {
                        if (Math.random() < 0.35) {
                            p.condition = 45.0f;
                            p.isBroken = false;
                            p.isBurning = false;
                            addLog("🔧 Главный механик спас ветряк [" + (r + 1) + "," + (c + 1) + "] (" + b.title + ")!");
                            sound.playSound("repair");
                        }
                    }
                }
            }
        }

        // Generation & Income
        double incomeThisTick = getIncomePerSecond() * dt;
        balance += incomeThisTick;

        // Science generation (0.08 SP/s per active turbine across all biomes)
        int activeCount = 0;
        for (TurbinePlot[][] bPlots : biomePlots.values()) {
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    if (!bPlots[r][c].isEmpty() && !bPlots[r][c].isBroken && !bPlots[r][c].isBurning) activeCount++;
                }
            }
        }
        float spGain = activeCount * 0.08f * dt;
        if (policyScience) spGain *= 2.0f;
        sciencePoints += spGain;
        if (engineersCount > 0) { balance -= engineersCount * dt; for (TurbinePlot[][] bp : biomePlots.values()) for (TurbinePlot[] row : bp) for (TurbinePlot p : row) if (!p.isEmpty()) { p.condition = Math.min(100, p.condition + engineersCount * dt * .12f); if (p.condition > 5) p.isBroken = false; } }

        // Carbon Credits & Hydrogen
        float kwTotal = getTotalOutputKW();
        totalEnergyGenerated += kwTotal / 3600.0 * dt;
        batteryCharge = Math.min(batteryCapacity, batteryCharge + kwTotal / 3600f * dt);
        carbonAccumulator += (kwTotal / 3600.0f) * dt;
        if (carbonAccumulator >= 1000.0f) {
            int newCC = (int)(carbonAccumulator / 1000.0f);
            carbonCredits += newCC;
            carbonAccumulator -= newCC * 1000.0f;
            addLog("🌿 ESG: +" + newCC + " Углеродных Кредитов (CC)!");
            floatingTexts.add(new FloatingText(300, 200, "+" + newCC + " CC", 0xFF2ECC71));
        }

        if (techHydrogenUnlocked && kwTotal > 0) {
            float effH2Cap = hydrogenCapacity * (policyBattery ? 1.5f : 1.0f);
            float h2Gain = (0.35f + (kwTotal / 5000.0f) * 0.45f) * dt;
            if (hydrogenStored < effH2Cap) {
                hydrogenStored = Math.min(effH2Cap, hydrogenStored + h2Gain);
            }
        }

        // Contract timer
        if (currentContract != null && !currentContract.completed) {
            currentContract.remainingSeconds -= dt;
            if (getTotalOutputKW() >= currentContract.targetKW) {
                currentContract.completed = true; contractsCompleted++;
                balance += currentContract.reward;
                addLog("🏆 Контракт '" + currentContract.title + "' выполнен! Награда: +$" + (int) currentContract.reward);
                sound.playSound("coin");
            } else if (currentContract.remainingSeconds <= 0) {
                addLog("⏳ Контракт истек. Новый заказ через минуту.");
                currentContract = Contract.generateRandom();
            }
        } else if (currentContract == null || currentContract.completed) {
            if (Math.random() < 0.01) {
                currentContract = Contract.generateRandom();
                addLog("📋 Новый контракт города: " + currentContract.title);
            }
        }

        // Update floating particles
        Iterator<FloatingText> it = floatingTexts.iterator();
        while (it.hasNext()) {
            if (!it.next().update()) {
                it.remove();
            }
        }
    }

    public void tapTurbine(int r, int c, float screenX, float screenY) {
        TurbinePlot plot = plots[r][c];
        if (plot.isEmpty()) return;

        // Tapping on burning turbine extinguishes it!
        if (plot.isBurning) {
            plot.extinguish();
            sound.playSound("repair");
            floatingTexts.add(new FloatingText(screenX, screenY, "💧 ПОТУШЕНО!", 0xFF00B4D8));
            addLog("🧯 Пожар на участке [" + (r + 1) + "," + (c + 1) + "] успешно ликвидирован!");
            return;
        }

        combo++; comboSeconds = 8;
        boolean isCrit = Math.random() < 0.18;
        double gain = (plot.type.baseKW * 0.4 * (isCrit ? 5 : 1.0) * (1 + Math.min(combo, 20) * .05)) * prestigeMultiplier;
        balance += gain;

        if (isCrit) {
            sound.playSound("crit");
            floatingTexts.add(new FloatingText(screenX, screenY, "+$" + (int) gain + " КРИТ!", 0xFFFFD700));
        } else {
            sound.playSound("click");
            floatingTexts.add(new FloatingText(screenX, screenY, "+$" + (int) gain, 0xFF10B981));
        }

        // Spin boost on tap
        plot.bladeAngle = (plot.bladeAngle + 25.0f) % 360.0f;
    }

    public boolean buildTurbine(int r, int c, TurbineType type) {
        TurbinePlot plot = plots[r][c];
        if (!plot.isEmpty()) return false;

        double cost = type.baseCost;
        if (balance >= cost) {
            balance -= cost;
            plot.type = type;
            plot.level = 1;
            plot.condition = 100.0f;
            plot.isBroken = false;
            plot.isBurning = false;
            addLog("🔨 Построен " + type.title + " на участке [" + (r + 1) + "," + (c + 1) + "]");
            sound.playSound("build");
            return true;
        }
        return false;
    }

    public boolean upgradeTurbine(int r, int c) {
        TurbinePlot plot = plots[r][c];
        if (plot.isEmpty() || plot.level >= 10) return false;

        double cost = plot.getUpgradeCost();
        if (balance >= cost) {
            balance -= cost;
            plot.upgrade();
            addLog("⬆️ " + plot.type.title + " улучшен до Lv." + plot.level);
            sound.playSound("upgrade");
            return true;
        }
        return false;
    }

    public boolean evolveTurbine(int r, int c) {
        TurbinePlot plot = plots[r][c];
        if (plot.isEmpty() || !plot.canEvolve()) return false;

        double cost = plot.getEvolutionCost();
        if (balance >= cost) {
            balance -= cost;
            TurbineType oldType = plot.type;
            plot.evolve();
            addLog("⚡ ЭВОЛЮЦИЯ! " + oldType.title + " ➔ " + plot.type.title);
            sound.playSound("evolve");
            return true;
        }
        return false;
    }

    public boolean repairTurbine(int r, int c) {
        TurbinePlot plot = plots[r][c];
        if (plot.isEmpty() || (plot.condition >= 100.0f && !plot.isBurning)) return false;

        double cost = plot.getRepairCost();
        if (balance >= cost) {
            balance -= cost;
            plot.repair();
            sound.playSound("repair");
            return true;
        }
        return false;
    }

    // Repair All with 15% discount
    public int repairAllTurbines() {
        double rawCost = 0.0;
        int count = 0;
        for (int r = 0; r < GRID_ROWS; r++) {
            for (int c = 0; c < GRID_COLS; c++) {
                TurbinePlot p = plots[r][c];
                if (!p.isEmpty() && (p.condition < 100.0f || p.isBroken || p.isBurning)) {
                    rawCost += p.getRepairCost();
                    count++;
                }
            }
        }
        if (count == 0) return 0;

        double finalCost = rawCost * 0.85; // 15% wholesale discount
        if (balance >= finalCost) {
            balance -= finalCost;
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    plots[r][c].repair();
                }
            }
            addLog("🛠️ Отремонтированы все турбины (" + count + " шт.) за $" + (int) finalCost + " (скидка 15%)!");
            sound.playSound("repair");
            return count;
        }
        return -1; // insufficient funds
    }

    // Extinguish all fires ($500 per fire)
    public int extinguishAllFires() {
        int count = 0;
        for (int r = 0; r < GRID_ROWS; r++) {
            for (int c = 0; c < GRID_COLS; c++) {
                if (plots[r][c].isBurning) count++;
            }
        }
        if (count == 0) return 0;

        double cost = count * 500.0;
        if (balance >= cost) {
            balance -= cost;
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    plots[r][c].extinguish();
                }
            }
            addLog("🧯 Потушены все пожары (" + count + " шт.) за $" + (int) cost + "!");
            sound.playSound("repair");
            return count;
        }
        return -1;
    }

    public boolean selectBiome(Biome b) {
        int idx = b.ordinal();
        if (unlockedBiomes[idx]) {
            currentBiome = b;
            plots = biomePlots.get(b);
            int count = countTurbinesInBiome(b);
            addLog("📍 Локация: " + b.title + " (" + count + "/" + (GRID_ROWS * GRID_COLS) + " вышек). Станции в других биомах приносят прибыль!");
            sound.playSound("upgrade");
            saveState();
            return true;
        }
        if (balance >= b.unlockCost) {
            balance -= b.unlockCost;
            unlockedBiomes[idx] = true;
            currentBiome = b;
            plots = biomePlots.get(b);
            addLog("🎉 Открыта новая локация: " + b.title + "! Старые фермы продолжают вырабатывать доход!");
            sound.playSound("evolve");
            saveState();
            return true;
        }
        return false;
    }

    public int countTurbinesInBiome(Biome b) {
        TurbinePlot[][] bp = biomePlots.get(b);
        if (bp == null) return 0;
        int count = 0;
        for (int r = 0; r < GRID_ROWS; r++) {
            for (int c = 0; c < GRID_COLS; c++) {
                if (!bp[r][c].isEmpty()) count++;
            }
        }
        return count;
    }

    public boolean unlockResearch(ResearchItem item) {
        if (item.unlocked) return false;
        if (sciencePoints >= item.costSP) {
            sciencePoints -= item.costSP;
            item.unlocked = true;
            if (item == ResearchItem.HYDROGEN_PLANT) {
                techHydrogenUnlocked = true;
            } else if (item == ResearchItem.ORBITAL_BEAM) {
                techOrbitalLink = true;
            }
            addLog("🔬 Исследование завершено: " + item.title);
            sound.playSound("coin");
            saveState();
            return true;
        }
        return false;
    }

    public boolean triggerPrestige() {
        if (balance < 100000.0) return false;

        prestigeCount++;
        prestigeMultiplier = 1.0 + (prestigeCount * 0.5);

        // Reset farm across all biomes
        balance = 1200.0;
        sciencePoints = 0.0f;
        for (TurbinePlot[][] bp : biomePlots.values()) {
            for (int r = 0; r < GRID_ROWS; r++) {
                for (int c = 0; c < GRID_COLS; c++) {
                    bp[r][c] = new TurbinePlot(r, c);
                }
            }
        }
        biomePlots.get(Biome.VALLEY)[0][0].type = TurbineType.SMALL;
        biomePlots.get(Biome.VALLEY)[0][0].level = 1;
        plots = biomePlots.get(currentBiome);

        addLog("👑 ПРЕСТИЖ R" + prestigeCount + "! Множитель x" + String.format(Locale.US, "%.1f", prestigeMultiplier));
        sound.playSound("rebirth");
        return true;
    }

    public String exportSaveCode() {
        if (sandbox) return "";
        saveState();
        try {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream out = new java.io.DataOutputStream(bytes);
            Map<String, ?> data = context.getSharedPreferences("WindTycoonPrefs",0).getAll();
            out.writeInt(data.size());
            for (Map.Entry<String, ?> entry : data.entrySet()) {
                out.writeUTF(entry.getKey()); Object value = entry.getValue();
                if (value instanceof String) { out.writeByte(0); out.writeUTF((String)value); }
                else if (value instanceof Float) { out.writeByte(1); out.writeFloat((Float)value); }
                else if (value instanceof Integer) { out.writeByte(2); out.writeInt((Integer)value); }
                else if (value instanceof Long) { out.writeByte(3); out.writeLong((Long)value); }
                else if (value instanceof Boolean) { out.writeByte(4); out.writeBoolean((Boolean)value); }
                else if (value instanceof java.util.Set) { out.writeByte(5); java.util.Set<?> set=(java.util.Set<?>)value; out.writeInt(set.size()); for(Object item:set) out.writeUTF(item.toString()); }
                else throw new IllegalArgumentException("Unsupported save field");
            }
            out.close();return "WT2:" + Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
        } catch(Exception ex) {addLog("Не удалось экспортировать сохранение");return "";}
    }
    public boolean importSaveCode(String code) {
        if (sandbox || code == null || code.length()>1000000) return false;
        if (!code.startsWith("WT2:")) return false;
        try {
            java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(Base64.decode(code.substring(4),Base64.DEFAULT)));
            int count=in.readInt();if(count<1||count>4096)return false;
            Map<String,Object> data=new java.util.HashMap<>();
            for(int i=0;i<count;i++) {
                String key=in.readUTF();Object value;
                switch(in.readByte()) {
                    case 0:value=in.readUTF();break;
                    case 1:float f=in.readFloat();if((Float.isNaN(f)||Float.isInfinite(f)))return false;value=f;break;
                    case 2:value=in.readInt();break;
                    case 3:value=in.readLong();break;
                    case 4:value=in.readBoolean();break;
                    case 5:int n=in.readInt();if(n<0||n>100)return false;java.util.Set<String> set=new java.util.HashSet<>();for(int j=0;j<n;j++)set.add(in.readUTF());value=set;break;
                    default:return false;
                }
                if(data.put(key,value)!=null)return false;
            }
            if(in.available()!=0)return false;
            double cash=Double.parseDouble((String)data.get("exactBalance"));
            if((Double.isNaN(cash)||Double.isInfinite(cash))||cash<0)return false;
            Biome.valueOf((String)data.get("currentBiome"));Season.valueOf((String)data.get("currentSeason"));
            saveState();
            Map<String,?> schema=context.getSharedPreferences("WindTycoonPrefs",0).getAll();
            for(Map.Entry<String,Object> entry:data.entrySet()) {
                Object old=schema.get(entry.getKey());
                if(old==null || (!(old instanceof java.util.Set && entry.getValue() instanceof java.util.Set) && !old.getClass().equals(entry.getValue().getClass())))return false;
                if(entry.getKey().endsWith("_type") && !((String)entry.getValue()).isEmpty())TurbineType.valueOf((String)entry.getValue());
            }
            SharedPreferences.Editor ed=context.getSharedPreferences("WindTycoonPrefs",0).edit();
            for(Map.Entry<String,Object> entry:data.entrySet()) {
                String k=entry.getKey();Object v=entry.getValue();
                if(v instanceof String)ed.putString(k,(String)v);
                else if(v instanceof Float)ed.putFloat(k,(Float)v);
                else if(v instanceof Integer)ed.putInt(k,(Integer)v);
                else if(v instanceof Long)ed.putLong(k,(Long)v);
                else if(v instanceof Boolean)ed.putBoolean(k,(Boolean)v);
                else { java.util.Set<String> set=new java.util.HashSet<>();for(Object item:(java.util.Set<?>)v)set.add(item.toString());ed.putStringSet(k,set); }
            }
            ed.putLong("lastSaveTimestamp",System.currentTimeMillis());ed.apply();achievements.clear();loadState();resetClock();return true;
        } catch(Exception ex) {return false;}
    }
    public void sellHydrogen() {
        if (!techHydrogenUnlocked || hydrogenStored <= 0.05f) return;
        double payout = hydrogenStored * 2.40;
        balance += payout;
        addLog("💧 Продано " + String.format(Locale.US, "%.1f", hydrogenStored) + " кг H₂ за +$" + (int) payout);
        floatingTexts.add(new FloatingText(300, 300, "+$" + (int) payout, 0xFF2ECC71));
        sound.playSound("coin");
        hydrogenStored = 0.0f;
    }

    public boolean buyPolicy(String policy) {
        if ("TARIFF".equals(policy)) {
            if (policyGreenTariff || carbonCredits < 50) return false;
            carbonCredits -= 50;
            policyGreenTariff = true;
            addLog("🌿 Принята политика: Зеленый тариф (+25% к ценам)!");
            sound.playSound("upgrade");
            return true;
        } else if ("DURABILITY".equals(policy)) {
            if (policyDurability || carbonCredits < 40) return false;
            carbonCredits -= 40;
            policyDurability = true;
            addLog("🛡️ Принята политика: Эко-Надёжность (-30% износ)!");
            sound.playSound("upgrade");
            return true;
        } else if ("SCIENCE".equals(policy)) {
            if (policyScience || carbonCredits < 60) return false;
            carbonCredits -= 60;
            policyScience = true;
            addLog("🔬 Принята политика: Муниципальный грант (x2 SP)!");
            sound.playSound("upgrade");
            return true;
        } else if ("BATTERY".equals(policy)) {
            if (policyBattery || carbonCredits < 80) return false;
            carbonCredits -= 80;
            policyBattery = true;
            addLog("🔋 Принята политика: Стратегический энергорезерв (+50% баки)!");
            sound.playSound("upgrade");
            return true;
        }
        return false;
    }

    public void saveState() {
        if (sandbox) return;
        try {
            SharedPreferences prefs = context.getSharedPreferences("WindTycoonPrefs", Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            ed.putString("exactBalance", Double.toString(balance));
            ed.putFloat("balance", (float) balance);
            ed.putString("energy", Double.toString(totalEnergyGenerated)); ed.putInt("contracts", contractsCompleted); ed.putInt("engineers", engineersCount); ed.putInt("skin", skin);
            ed.putInt("aero", aeroLevel); ed.putInt("carbon", carbonLevel); ed.putInt("drones", drones); ed.putBoolean("rod", lightningRod); ed.putBoolean("radar", stormRadar); ed.putStringSet("achievements", achievements);
            ed.putFloat("batteryCapacity", batteryCapacity); ed.putFloat("batteryCharge", batteryCharge);
            ed.putFloat("sciencePoints", sciencePoints);
            ed.putInt("prestigeCount", prestigeCount);
            ed.putBoolean("hasTech", hasTechSupport);
            ed.putBoolean("hasInsurance", hasInsurance);
            ed.putLong("lastSaveTimestamp", System.currentTimeMillis());
            ed.putString("currentBiome", currentBiome.name());
            ed.putString("currentSeason", currentSeason.name());

            ed.putFloat("hydrogenStored", hydrogenStored);
            ed.putFloat("hydrogenCapacity", hydrogenCapacity);
            ed.putBoolean("techHydrogenUnlocked", techHydrogenUnlocked);
            ed.putBoolean("techOrbitalLink", techOrbitalLink);
            ed.putInt("carbonCredits", carbonCredits);
            ed.putFloat("carbonAccumulator", carbonAccumulator);
            ed.putBoolean("policyGreenTariff", policyGreenTariff);
            ed.putBoolean("policyDurability", policyDurability);
            ed.putBoolean("policyScience", policyScience);
            ed.putBoolean("policyBattery", policyBattery);

            for (int i = 0; i < unlockedBiomes.length; i++) {
                ed.putBoolean("bio_" + i, unlockedBiomes[i]);
            }

            for (ResearchItem item : ResearchItem.values()) {
                ed.putBoolean("res_" + item.name(), item.unlocked);
            }

            for (Map.Entry<Biome, TurbinePlot[][]> entry : biomePlots.entrySet()) {
                Biome b = entry.getKey();
                TurbinePlot[][] bPlots = entry.getValue();
                for (int r = 0; r < GRID_ROWS; r++) {
                    for (int c = 0; c < GRID_COLS; c++) {
                        TurbinePlot p = bPlots[r][c];
                        String prefix = "bp_" + b.name() + "_" + r + "_" + c + "_";
                        ed.putString(prefix + "type", p.type != null ? p.type.name() : "");
                        ed.putInt(prefix + "level", p.level);
                        ed.putFloat(prefix + "condition", p.condition);
                        ed.putBoolean(prefix + "burning", p.isBurning);
                    }
                }
            }
            ed.putFloat("seasonTimer", seasonTimer); ed.putFloat("windSpeed", windSpeed); ed.putFloat("timeOfDay", timeOfDay);
            ed.apply();
        } catch (Exception ignored) {}
    }

    public void loadState() {
        if (sandbox) return;
        try {
            SharedPreferences prefs = context.getSharedPreferences("WindTycoonPrefs", Context.MODE_PRIVATE);
            if (!prefs.contains("balance")) return;

            balance = Double.parseDouble(prefs.getString("exactBalance", Float.toString(prefs.getFloat("balance", 1200f))));
            totalEnergyGenerated = Double.parseDouble(prefs.getString("energy", "0")); contractsCompleted = prefs.getInt("contracts", 0); engineersCount = prefs.getInt("engineers", 0); skin = prefs.getInt("skin", 0);
            aeroLevel=prefs.getInt("aero",0); carbonLevel=prefs.getInt("carbon",0); drones=prefs.getInt("drones",0); lightningRod=prefs.getBoolean("rod",false); stormRadar=prefs.getBoolean("radar",false); achievements.addAll(prefs.getStringSet("achievements", java.util.Collections.emptySet()));
            batteryCapacity = prefs.getFloat("batteryCapacity", 0); batteryCharge = prefs.getFloat("batteryCharge", 0);
            seasonTimer = prefs.getFloat("seasonTimer", 0); windSpeed = prefs.getFloat("windSpeed", 8.5f); timeOfDay = prefs.getFloat("timeOfDay", .35f);
            sciencePoints = prefs.getFloat("sciencePoints", 0.0f);
            prestigeCount = prefs.getInt("prestigeCount", 0);
            prestigeMultiplier = 1.0 + (prestigeCount * 0.5);
            hasTechSupport = prefs.getBoolean("hasTech", false);
            hasInsurance = prefs.getBoolean("hasInsurance", false);

            hydrogenStored = prefs.getFloat("hydrogenStored", 0.0f);
            hydrogenCapacity = prefs.getFloat("hydrogenCapacity", 500.0f);
            techHydrogenUnlocked = prefs.getBoolean("techHydrogenUnlocked", false);
            techOrbitalLink = prefs.getBoolean("techOrbitalLink", false);
            carbonCredits = prefs.getInt("carbonCredits", 0);
            carbonAccumulator = prefs.getFloat("carbonAccumulator", 0.0f);
            policyGreenTariff = prefs.getBoolean("policyGreenTariff", false);
            policyDurability = prefs.getBoolean("policyDurability", false);
            policyScience = prefs.getBoolean("policyScience", false);
            policyBattery = prefs.getBoolean("policyBattery", false);

            String bName = prefs.getString("currentBiome", "VALLEY");
            try { currentBiome = Biome.valueOf(bName); } catch (Exception e) { currentBiome = Biome.VALLEY; }

            String sName = prefs.getString("currentSeason", "SPRING");
            try { currentSeason = Season.valueOf(sName); } catch (Exception e) { currentSeason = Season.SPRING; }

            for (int i = 0; i < unlockedBiomes.length; i++) {
                unlockedBiomes[i] = prefs.getBoolean("bio_" + i, i == 0);
            }

            for (ResearchItem item : ResearchItem.values()) {
                item.unlocked = prefs.getBoolean("res_" + item.name(), false);
            }
            if (ResearchItem.HYDROGEN_PLANT.unlocked) techHydrogenUnlocked = true;
            if (ResearchItem.ORBITAL_BEAM.unlocked) techOrbitalLink = true;

            for (Map.Entry<Biome, TurbinePlot[][]> entry : biomePlots.entrySet()) {
                Biome b = entry.getKey();
                TurbinePlot[][] bPlots = entry.getValue();
                for (int r = 0; r < GRID_ROWS; r++) {
                    for (int c = 0; c < GRID_COLS; c++) {
                        String prefix = "bp_" + b.name() + "_" + r + "_" + c + "_";
                        String typeName = prefs.getString(prefix + "type", "");
                        if (typeName.isEmpty() && b == Biome.VALLEY) {
                            typeName = prefs.getString("p_" + r + "_" + c + "_type", "");
                            if (!typeName.isEmpty()) {
                                prefix = "p_" + r + "_" + c + "_";
                            }
                        }
                        if (!typeName.isEmpty()) {
                            try {
                                bPlots[r][c].type = TurbineType.valueOf(typeName);
                                bPlots[r][c].level = prefs.getInt(prefix + "level", 1);
                                bPlots[r][c].condition = prefs.getFloat(prefix + "condition", 100.0f);
                                bPlots[r][c].isBurning = prefs.getBoolean(prefix + "burning", false);
                                bPlots[r][c].isBroken = bPlots[r][c].condition <= 0.0f;
                            } catch (Exception ignored) {}
                        } else {
                            bPlots[r][c].type = null;
                        }
                    }
                }
            }
            plots = biomePlots.get(currentBiome);
            if (plots == null) {
                currentBiome = Biome.VALLEY;
                plots = biomePlots.get(Biome.VALLEY);
            }
        } catch (Exception ignored) {}
    }
}
