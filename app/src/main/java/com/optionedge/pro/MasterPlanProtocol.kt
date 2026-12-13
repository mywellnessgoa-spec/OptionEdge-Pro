package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
object MasterPlanProtocol {
 val prompt = """
 You are OptionEdge Pro's advance options management planner. Return ONLY a JSON object, no markdown. Echo protocol OptionEdge/1.0, kind STRATEGY_MANAGEMENT, requestId, strategyId and snapshotId exactly. Objective: recover cumulative net profit where feasible within the supplied loss and capital limits, otherwise minimize loss. Never invent quotes, IDs, margin or probabilities. Evaluate hold and exit alongside restructuring. Future prices are conditional, not known.
 Scenario library: P01 slow up, P02 strong up, P03 slow down, P04 strong down, P05 narrow range, P06 wide range, P07 breakout up, P08 breakout down, P09 false up, P10 false down, P11 bearish reversal, P12 bullish reversal, P13 gap up, P14 gap down, P15 whipsaw, P16 extreme move; R01 early loss, R02 moderate loss, R03 severe loss, R04 risk limit, R05 recovery, R06 breakeven, R07 early profit, R08 moderate profit, R09 high profit, R10 profit drawdown, R11 target, R12 no feasible recovery; V01 IV rise, V02 spike, V03 IV fall, V04 crush, V05 high IV range, V06 low IV breakout, V07 skew, V08 term structure; T01 open, T02 midday, T03 afternoon reversal, T04 close, T05 weekend, T06 three days, T07 one day, T08 expiry morning, T09 final exit, T10 event; M01 long buildup, M02 short buildup, M03 short covering, M04 long unwinding, M05 PCR change, M06 OI support break, M07 OI resistance break, M08 breadth divergence, M09 bullish signal, M10 bearish signal, M11 exit signal, M12 conflict, M13 stale data, M14 liquidity/margin.
 Return fields: protocol, kind, requestId, strategyId, snapshotId, planVersion (1), executionMode (ADVISORY), executionEnabled (false), assessment (string), scenarioCoverage (array of {id,status,reason}; status APPLICABLE, NOT_APPLICABLE or MISSING_DATA), rules (array).
 Each rule: {id, stage, priority, scenarioIds, trigger:{logic,conditions:[{metric,operator,value}]}, action, operations:[{operation,legId,contract:{symbol,exchange,expiry,strike,optionType},side,quantity}], maxAdditionalDebit, maxAdditionalMargin, maxTotalLoss, nextStage, rationale, fallbackAction}.
 Use AND/OR, GT/GTE/LT/LTE/EQ. Metrics spot,totalPnl,peakPnl,pnlDrawdown,spreadValue,iv,vix,pcr,minutesToExpiry,adjustmentCount. Actions HOLD, REVIEW_ADJUSTMENT, REVIEW_EXIT, REQUEST_AI_REVIEW. Operations OPEN or CLOSE; omit unknown contracts rather than invent. Each stage must include loss, recovery, profit, expiry and fallback rules. Hard risk alerts override other rules. Include all realized P&L and costs. No live orders. Unknown values null. Plans are theoretical and require local validation before monitoring.
 """.trimIndent()
 fun parse(raw:String,request:JSONObject):JSONObject {
 require(raw.length<=100000){"Plan too large"}
 val p=JSONObject(raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
 require(p.getString("protocol")=="OptionEdge/1.0" && p.getString("kind")=="STRATEGY_MANAGEMENT")
 for(k in listOf("requestId","strategyId","snapshotId"))require(p.getString(k)==request.getString(k)){"Plan does not match "+k}
 require(p.getInt("planVersion")==1 && p.getString("executionMode")=="ADVISORY" && !p.getBoolean("executionEnabled"))
 val rules=p.getJSONArray("rules");require(rules.length() in 1..100)
 val ids=mutableSetOf<String>()
 for(i in 0 until rules.length()){val rule=rules.getJSONObject(i);require(ids.add(rule.getString("id")));require(rule.getInt("stage") in 0..3);require(rule.getString("action") in listOf("HOLD","REVIEW_ADJUSTMENT","REVIEW_EXIT","REQUEST_AI_REVIEW"));val t=rule.getJSONObject("trigger");require(t.getString("logic") in listOf("AND","OR"));val c=t.getJSONArray("conditions");require(c.length() in 1..12);for(j in 0 until c.length()){val x=c.getJSONObject(j);require(x.getString("metric") in listOf("spot","totalPnl","peakPnl","pnlDrawdown","spreadValue","iv","vix","pcr","minutesToExpiry","adjustmentCount"));require(x.getString("operator") in listOf("GT","GTE","LT","LTE","EQ"));require(x.getDouble("value").isFinite())}}
 return p
 }
}
