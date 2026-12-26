package com.guild.guild;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class GuildBank
{
    private final AtomicLong balance = new AtomicLong(0L);
    private final Map<String, Map<Long, Long>> depositHistory = new ConcurrentHashMap<>();
    private final Map<String, Map<Long, Long>> withdrawHistory = new ConcurrentHashMap<>();

    private static final int DEFAULT_MAX_RECORDS_PER_PLAYER = 50;
    private volatile int maxRecordsPerPlayer = DEFAULT_MAX_RECORDS_PER_PLAYER;

    public void setMaxRecordsPerPlayer(int maxRecords)
    {
        this.maxRecordsPerPlayer = maxRecords > 0 ? maxRecords : DEFAULT_MAX_RECORDS_PER_PLAYER;
    }

    public int getMaxRecordsPerPlayer()
    {
        return maxRecordsPerPlayer;
    }

    public long getBalance()
    {
        return balance.get();
    }

    public void setBalance(long amount)
    {
        balance.set(amount);
    }

    public boolean deposit(long amount)
    {
        if (amount <= 0L) return false;
        balance.addAndGet(amount);
        return true;
    }

    public boolean withdraw(long amount)
    {
        if (amount <= 0L) return false;
        while (true)
        {
            long current = balance.get();
            if (current < amount) return false;
            if (balance.compareAndSet(current, current - amount)) return true;
        }
    }

    public void addDepositRecord(String playerName, long amount)
    {
        record(depositHistory, playerName, amount);
    }

    public void addWithdrawRecord(String playerName, long amount)
    {
        record(withdrawHistory, playerName, amount);
    }

    private void record(Map<String, Map<Long, Long>> history, String playerName, long amount)
    {
        Map<Long, Long> records = history.computeIfAbsent(playerName, k -> new ConcurrentHashMap<>());
        long timestamp = System.currentTimeMillis();
        synchronized (records)
        {
            while (records.containsKey(timestamp))
            {
                timestamp++;
            }
            records.put(timestamp, amount);
            trimHistory(records);
        }
    }

    private void trimHistory(Map<Long, Long> records)
    {
        int limit = maxRecordsPerPlayer;
        if (records.size() <= limit) return;

        ArrayList<Long> timestamps = new ArrayList<>(records.keySet());
        Collections.sort(timestamps);
        int toRemove = timestamps.size() - limit;
        for (int i = 0; i < toRemove; i++)
        {
            records.remove(timestamps.get(i));
        }
    }

    public Map<String, Map<Long, Long>> getDepositHistory()
    {
        Map<String, Map<Long, Long>> result = new ConcurrentHashMap<>();
        depositHistory.forEach((name, records) ->
            result.put(name, new ConcurrentHashMap<>(records)));
        return result;
    }

    public Map<String, Map<Long, Long>> getWithdrawHistory()
    {
        Map<String, Map<Long, Long>> result = new ConcurrentHashMap<>();
        withdrawHistory.forEach((name, records) ->
            result.put(name, new ConcurrentHashMap<>(records)));
        return result;
    }

    public void clearHistory()
    {
        depositHistory.clear();
        withdrawHistory.clear();
    }
}
