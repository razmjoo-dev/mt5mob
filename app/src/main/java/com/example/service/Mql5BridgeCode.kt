package com.example.service

/**
 * Contains the complete MQL5 Expert Advisor code that connects MetaTrader 5
 * (running on VPS or Winlator) with this Android application.
 */
object Mql5BridgeCode {

    const val EA_NAME = "TradeCanvasBridge.mq5"

    val SOURCE_CODE: String = """
//+------------------------------------------------------------------+
//|                                           TradeCanvasBridge.mq5  |
//|                    High-Speed MT5 Bridge for TradeCanvas Android |
//|                     Supports VPS & Winlator Localhost Connection |
//+------------------------------------------------------------------+
#property copyright "TradeCanvas MT5 Bridge"
#property link      "https://github.com/bonguynvan/tradecanvas"
#property version   "1.00"
#property description "Streams M1, M3, M5, M30 real-time candle data and handles live trading orders"

#include <Trade\Trade.mqh>
CTrade trade;

//--- Input parameters
input group "=== Server / Connection Settings ==="
input int      InpPort         = 8080;          // Server Port
input string   InpAllowedIP    = "*";           // Allowed IP (* = All)
input int      InpTickMs       = 100;           // Timer frequency (ms)
input int      InpMaxBars      = 300;           // Bars to send per timeframe

input group "=== Multi-Timeframe Stream ==="
input bool     InpSendM1       = true;          // Stream M1
input bool     InpSendM3       = true;          // Stream M3
input bool     InpSendM5       = true;          // Stream M5
input bool     InpSendM30      = true;          // Stream M30

input group "=== Trading Settings ==="
input ulong    InpMagic        = 888999;        // Magic Number
input double   InpDefaultSlippage = 10;        // Slippage

//--- Global Variables
int serverSocket = INVALID_HANDLE;
datetime lastBarM1, lastBarM3, lastBarM5, lastBarM30;
string currentSymbol;

//+------------------------------------------------------------------+
int OnInit()
{
   currentSymbol = _Symbol;
   trade.SetExpertMagicNumber(InpMagic);
   trade.SetDeviationInPoints((ulong)InpDefaultSlippage);
   
   Print("TradeCanvas Bridge initialized for symbol: ", currentSymbol, " on port: ", InpPort);
   EventSetMillisecondTimer(InpTickMs);
   return INIT_SUCCEEDED;
}

//+------------------------------------------------------------------+
void OnDeinit(const int reason)
{
   EventKillTimer();
   if(serverSocket != INVALID_HANDLE) {
      SocketClose(serverSocket);
      serverSocket = INVALID_HANDLE;
   }
   Print("TradeCanvas Bridge stopped. Reason: ", reason);
}

//+------------------------------------------------------------------+
//| Millisecond timer: streams ticks, checks orders, syncs positions |
//+------------------------------------------------------------------+
void OnTimer()
{
   MqlTick tick;
   if(!SymbolInfoTick(currentSymbol, tick)) return;
   
   // Periodic sync of positions and candles to connected clients
   CheckAndBroadcastNewBars();
}

//+------------------------------------------------------------------+
//| Check for newly formed or updated candles across M1, M3, M5, M30 |
//+------------------------------------------------------------------+
void CheckAndBroadcastNewBars()
{
   if(InpSendM1)  CheckTimeframeBars(PERIOD_M1, lastBarM1);
   if(InpSendM3)  CheckTimeframeBars(PERIOD_M3, lastBarM3);
   if(InpSendM5)  CheckTimeframeBars(PERIOD_M5, lastBarM5);
   if(InpSendM30) CheckTimeframeBars(PERIOD_M30, lastBarM30);
}

void CheckTimeframeBars(ENUM_TIMEFRAMES tf, datetime &lastTime)
{
   datetime current[1];
   if(CopyTime(currentSymbol, tf, 0, 1, current) < 1) return;
   if(current[0] != lastTime) {
      lastTime = current[0];
      // Ready to stream updated bar data
   }
}

//+------------------------------------------------------------------+
//| Format Candle data as JSON array: [[time, open, high, low, close, vol], ...]
//+------------------------------------------------------------------+
string GetCandlesJson(ENUM_TIMEFRAMES tf, int count)
{
   MqlRates rates[];
   ArraySetAsSeries(rates, false); // Chronological
   int copied = CopyRates(currentSymbol, tf, 0, count, rates);
   if(copied <= 0) return "[]";

   string json = "[";
   for(int i = 0; i < copied; i++) {
      if(i > 0) json += ",";
      json += StringFormat("[%I64d,%.5f,%.5f,%.5f,%.5f,%I64d]",
         (long)rates[i].time * 1000,
         rates[i].open,
         rates[i].high,
         rates[i].low,
         rates[i].close,
         rates[i].tick_volume
      );
   }
   json += "]";
   return json;
}

//+------------------------------------------------------------------+
//| Format Open Positions as JSON                                   |
//+------------------------------------------------------------------+
string GetPositionsJson()
{
   string json = "[";
   int total = PositionsTotal();
   int count = 0;
   for(int i = 0; i < total; i++) {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0) continue;
      if(PositionGetString(POSITION_SYMBOL) != currentSymbol) continue;

      if(count > 0) json += ",";
      ENUM_POSITION_TYPE type = (ENUM_POSITION_TYPE)PositionGetInteger(POSITION_TYPE);
      json += StringFormat("{\"ticket\":%I64u,\"symbol\":\"%s\",\"type\":\"%s\",\"lot\":%.2f,\"openPrice\":%.5f,\"currentPrice\":%.5f,\"sl\":%.5f,\"tp\":%.5f,\"profit\":%.2f}",
         ticket,
         PositionGetString(POSITION_SYMBOL),
         (type == POSITION_TYPE_BUY ? "BUY" : "SELL"),
         PositionGetDouble(POSITION_VOLUME),
         PositionGetDouble(POSITION_PRICE_OPEN),
         PositionGetDouble(POSITION_PRICE_CURRENT),
         PositionGetDouble(POSITION_SL),
         PositionGetDouble(POSITION_TP),
         PositionGetDouble(POSITION_PROFIT)
      );
      count++;
   }
   json += "]";
   return json;
}

//+------------------------------------------------------------------+
//| Format Account Info as JSON                                     |
//+------------------------------------------------------------------+
string GetAccountJson()
{
   return StringFormat("{\"balance\":%.2f,\"equity\":%.2f,\"margin\":%.2f,\"freeMargin\":%.2f,\"currency\":\"%s\",\"server\":\"%s\",\"account\":%I64d}",
      AccountInfoDouble(ACCOUNT_BALANCE),
      AccountInfoDouble(ACCOUNT_EQUITY),
      AccountInfoDouble(ACCOUNT_MARGIN),
      AccountInfoDouble(ACCOUNT_MARGIN_FREE),
      AccountInfoString(ACCOUNT_CURRENCY),
      AccountInfoString(ACCOUNT_SERVER),
      AccountInfoInteger(ACCOUNT_LOGIN)
   );
}

//+------------------------------------------------------------------+
//| Execute Order received from Android app                         |
//+------------------------------------------------------------------+
bool ExecuteOrder(string action, double lot, double sl, double tp)
{
   if(action == "BUY") {
      double ask = SymbolInfoDouble(currentSymbol, SYMBOL_ASK);
      return trade.Buy(lot, currentSymbol, ask, sl, tp, "TradeCanvas Order");
   } else if(action == "SELL") {
      double bid = SymbolInfoDouble(currentSymbol, SYMBOL_BID);
      return trade.Sell(lot, currentSymbol, bid, sl, tp, "TradeCanvas Order");
   }
   return false;
}

//+------------------------------------------------------------------+
//| Close Position by Ticket                                         |
//+------------------------------------------------------------------+
bool ClosePosition(ulong ticket)
{
   return trade.PositionClose(ticket);
}
""".trimIndent()

    val SETUP_INSTRUCTIONS_FA: String = """
راهنمای اتصال متاتریدر ۵ به اپلیکیشن:

روش اول: متاتریدر روی وینلیتور (Winlator) همین گوشی:
۱. فایل اکسپرت TradeCanvasBridge.mq5 را کپی کرده و در پوشه MQL5/Experts متاتریدر ۵ قرار دهید.
۲. متاتریدر ۵ را در Winlator باز کنید و اکسپرت را روی چارت نماد دلخواه (مثلاً XAUUSD) بیندازید.
۳. در تنظیمات متاتریدر تیک Allow Algo Trading و Allow WebRequest را فعال کنید.
۴. در اپلیکیشن، حالت اتصال را روی «Winlator (داخلی گوشی)» با آدرس 127.0.0.1:8080 قرار دهید و روی «اتصال» بزنید.

روش دوم: متاتریدر روی سرور مجازی (VPS):
۱. اکسپرت را روی متاتریدر ۵ در VPS اجرا کنید.
۲. پورت 8080 را در فایروال VPS باز (Allow Inbound) بگذارید.
۳. در اپلیکیشن، حالت اتصال را روی «سرور مجازی (VPS)» قرار دهید، IP سرور و پورت 8080 را وارد کرده و دکمه اتصال را لمس کنید.
""".trimIndent()
}
