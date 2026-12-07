package com.sgsk.wealth.mobile.domain

import com.sgsk.wealth.mobile.data.model.PortfolioPosition
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

// ── Average Cost Simulator ───────────────────────────────────────────────

enum class TradeAction { BUY, SELL }

data class PositionSnapshot(
    val totalShares: Double,
    val totalCost: Double,
    val averageCost: Double,
    val currentPrice: Double,
    val holdingValue: Double = totalShares * currentPrice,
    val unrealizedPL: Double = if (totalShares > 0.0 && currentPrice > 0.0) totalShares * currentPrice - totalCost else 0.0,
    val unrealizedPLPercent: Double = if (totalCost > 0.0) {
        ((totalShares * currentPrice - totalCost) / totalCost) * 100.0
    } else {
        0.0
    },
)

data class SimulatedStep(
    val action: TradeAction,
    val shares: Double,
    val price: Double,
    val feePercent: Double = 0.0,
    val feeAmount: Double = 0.0,
    val totalCost: Double = 0.0,
)

data class AvgCostSimulationResult(
    val initial: PositionSnapshot,
    val totalShares: Double,
    val averageCost: Double,
    val totalCost: Double,
    val holdingValue: Double,
    val unrealizedPL: Double,
    val unrealizedPLPercent: Double,
    val realizedPL: Double,
    val totalOutlay: Double,
    val totalProceeds: Double,
    val totalFees: Double,
    val deltaAvgCost: Double,
    val deltaAvgCostPercent: Double,
    val processedSteps: List<SimulatedStep>,
)

data class TargetAvgCostGoalResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val requiredShares: Double = 0.0,
    val requiredCapital: Double = 0.0,
    val feeAmount: Double = 0.0,
    val totalOutlay: Double = 0.0,
    val newTotalShares: Double = 0.0,
    val newTotalCost: Double = 0.0,
    val achievedAvgCost: Double = 0.0,
)

// ── TVM Calculator ───────────────────────────────────────────────────────

enum class CompoundingFrequency(val periodsPerYear: Int, val label: String) {
    DAILY(365, "Daily (365/yr)"),
    WEEKLY(52, "Weekly (52/yr)"),
    BIWEEKLY(26, "Biweekly (26/yr)"),
    SEMIMONTHLY(24, "Semimonthly (24/yr)"),
    MONTHLY(12, "Monthly (12/yr)"),
    QUARTERLY(4, "Quarterly (4/yr)"),
    SEMIANNUALLY(2, "Semiannually (2/yr)"),
    ANNUALLY(1, "Annually (1/yr)"),
}

enum class PaymentTiming { END, BEGINNING }
enum class TvmSolveMode { FV, PMT, PV, N, RATE }

data class TvmScheduleEntry(
    val year: Int,
    val period: Int,
    val startBalance: Double,
    val contributions: Double,
    val interestEarned: Double,
    val endBalance: Double,
    val totalContributionsToDate: Double,
    val totalInterestToDate: Double,
)

data class TvmCalculationResult(
    val mode: TvmSolveMode,
    val futureValue: Double,
    val presentValue: Double,
    val payment: Double,
    val annualRatePct: Double,
    val years: Double,
    val compounding: CompoundingFrequency,
    val totalPeriods: Int,
    val totalPrincipal: Double,
    val totalContributions: Double,
    val totalInvested: Double,
    val totalInterestEarned: Double,
    val effectiveAnnualRatePct: Double,
    val multiplier: Double,
    val schedule: List<TvmScheduleEntry>,
    val isValid: Boolean = true,
    val errorMessage: String? = null,
)

// ── Rebalance Planner ────────────────────────────────────────────────────

enum class RebalanceMode { STANDARD, NO_SELL_MIN_INFLOW, NO_SELL_CASH_DEPOSIT }

data class RebalanceItemResult(
    val symbol: String,
    val displaySymbol: String,
    val assetType: String,
    val currentValue: Double,
    val currentPrice: Double,
    val currentPercent: Double,
    val targetPercent: Double,
    val targetValue: Double,
    val deltaValue: Double,
    val deltaShares: Double,
    val action: String,
)

data class RebalancePlanSummary(
    val mode: RebalanceMode,
    val totalCurrentValue: Double,
    val totalTargetValue: Double,
    val totalBuyAmount: Double,
    val totalSellAmount: Double,
    val cashRequired: Double,
    val items: List<RebalanceItemResult>,
    val isValid: Boolean,
    val errorMessage: String? = null,
)

object Calculators {

    private fun roundTo(value: Double, decimals: Int): Double {
        if (!value.isFinite()) return 0.0
        val factor = 10.0.pow(decimals)
        return round(value * factor) / factor
    }

    // ── Avg Cost ─────────────────────────────────────────────────────────

    fun simulateAvgCost(
        initial: PositionSnapshot,
        steps: List<SimulatedStep>,
    ): AvgCostSimulationResult {
        var curShares = max(0.0, initial.totalShares)
        var curCost = max(0.0, initial.totalCost)
        var curAvg = if (curShares > 0.0) curCost / curShares else initial.averageCost

        var totalOutlay = 0.0
        var totalProceeds = 0.0
        var totalFees = 0.0
        var realizedPL = 0.0

        val processed = mutableListOf<SimulatedStep>()

        for (step in steps) {
            val feePct = max(0.0, step.feePercent)
            val shares = max(0.0, step.shares)
            val price = max(0.0, step.price)
            if (shares == 0.0 || price == 0.0) continue

            if (step.action == TradeAction.BUY) {
                val gross = shares * price
                val feeAmt = gross * (feePct / 100.0)
                val stepCost = gross + feeAmt
                curShares += shares
                curCost += stepCost
                curAvg = if (curShares > 0.0) curCost / curShares else 0.0
                totalOutlay += stepCost
                totalFees += feeAmt
                processed.add(step.copy(shares = shares, price = price, feePercent = feePct, feeAmount = feeAmt, totalCost = stepCost))
            } else {
                val sellShares = min(shares, curShares)
                if (sellShares <= 0.0) continue
                val gross = sellShares * price
                val feeAmt = gross * (feePct / 100.0)
                val netProceeds = gross - feeAmt
                val costBasisSold = sellShares * curAvg
                val stepRealized = netProceeds - costBasisSold

                curShares -= sellShares
                curCost = max(0.0, curCost - costBasisSold)
                curAvg = if (curShares > 0.0) curCost / curShares else 0.0

                totalProceeds += netProceeds
                totalFees += feeAmt
                realizedPL += stepRealized
                processed.add(step.copy(shares = sellShares, price = price, feePercent = feePct, feeAmount = feeAmt, totalCost = netProceeds))
            }
        }

        val marketPrice = initial.currentPrice
        val holdingValue = curShares * marketPrice
        val unrealizedPL = if (curShares > 0.0 && marketPrice > 0.0) holdingValue - curCost else 0.0
        val unrealizedPLPercent = if (curCost > 0.0) (unrealizedPL / curCost) * 100.0 else 0.0
        val deltaAvgCost = curAvg - initial.averageCost
        val deltaAvgCostPercent = if (initial.averageCost > 0.0) (deltaAvgCost / initial.averageCost) * 100.0 else 0.0

        return AvgCostSimulationResult(
            initial = initial,
            totalShares = curShares,
            averageCost = curAvg,
            totalCost = curCost,
            holdingValue = holdingValue,
            unrealizedPL = unrealizedPL,
            unrealizedPLPercent = unrealizedPLPercent,
            realizedPL = realizedPL,
            totalOutlay = totalOutlay,
            totalProceeds = totalProceeds,
            totalFees = totalFees,
            deltaAvgCost = deltaAvgCost,
            deltaAvgCostPercent = deltaAvgCostPercent,
            processedSteps = processed,
        )
    }

    fun solveTargetAvgCostGoal(
        currentShares: Double,
        currentAvgCost: Double,
        targetAvgCost: Double,
        purchasePrice: Double,
        feePercent: Double = 0.0,
    ): TargetAvgCostGoalResult {
        val feePct = max(0.0, feePercent)
        if (currentShares < 0.0 || currentAvgCost < 0.0 || targetAvgCost <= 0.0 || purchasePrice <= 0.0) {
            return TargetAvgCostGoalResult(isValid = false, errorMessage = "Enter valid positive values.")
        }
        val effectivePrice = purchasePrice * (1.0 + feePct / 100.0)
        if (currentShares == 0.0) {
            return TargetAvgCostGoalResult(
                isValid = true,
                requiredShares = 1.0,
                requiredCapital = purchasePrice,
                feeAmount = purchasePrice * (feePct / 100.0),
                totalOutlay = effectivePrice,
                newTotalShares = 1.0,
                newTotalCost = effectivePrice,
                achievedAvgCost = effectivePrice,
            )
        }
        if (targetAvgCost < currentAvgCost && effectivePrice >= targetAvgCost) {
            return TargetAvgCostGoalResult(
                isValid = false,
                errorMessage = "Effective purchase price must be below target average cost to average down.",
            )
        }
        if (targetAvgCost > currentAvgCost && effectivePrice <= targetAvgCost) {
            return TargetAvgCostGoalResult(
                isValid = false,
                errorMessage = "Effective purchase price must be above target average cost to average up.",
            )
        }
        if (abs(targetAvgCost - currentAvgCost) < 0.0001) {
            return TargetAvgCostGoalResult(
                isValid = true,
                newTotalShares = currentShares,
                newTotalCost = currentShares * currentAvgCost,
                achievedAvgCost = currentAvgCost,
            )
        }

        val numerator = currentShares * (currentAvgCost - targetAvgCost)
        val denominator = targetAvgCost - effectivePrice
        if (abs(denominator) < 1e-6) {
            return TargetAvgCostGoalResult(isValid = false, errorMessage = "Cannot divide by zero.")
        }
        val reqShares = numerator / denominator
        if (!reqShares.isFinite() || reqShares < 0.0) {
            return TargetAvgCostGoalResult(isValid = false, errorMessage = "No feasible solution.")
        }

        val reqCap = reqShares * purchasePrice
        val feeAmt = reqCap * (feePct / 100.0)
        val totalOutlay = reqCap + feeAmt
        val newShares = currentShares + reqShares
        val newCost = currentShares * currentAvgCost + totalOutlay
        val achieved = if (newShares > 0.0) newCost / newShares else 0.0

        return TargetAvgCostGoalResult(
            isValid = true,
            requiredShares = reqShares,
            requiredCapital = reqCap,
            feeAmount = feeAmt,
            totalOutlay = totalOutlay,
            newTotalShares = newShares,
            newTotalCost = newCost,
            achievedAvgCost = achieved,
        )
    }

    // ── TVM ──────────────────────────────────────────────────────────────

    fun calculateFutureValue(
        pv: Double,
        pmt: Double,
        annualRatePct: Double,
        years: Double,
        compounding: CompoundingFrequency = CompoundingFrequency.MONTHLY,
        timing: PaymentTiming = PaymentTiming.END,
    ): Double {
        val m = compounding.periodsPerYear.toDouble()
        val n = max(0.0, years * m)
        val i = annualRatePct / 100.0 / m
        val t = if (timing == PaymentTiming.BEGINNING) 1.0 else 0.0
        if (n == 0.0) return max(0.0, pv)
        if (abs(i) < 1e-12) return max(0.0, pv + pmt * n)
        val growth = (1.0 + i).pow(n)
        val fvPv = pv * growth
        val fvPmt = pmt * ((growth - 1.0) / i) * (1.0 + i * t)
        return max(0.0, fvPv + fvPmt)
    }

    fun calculatePresentValue(
        targetFv: Double,
        pmt: Double,
        annualRatePct: Double,
        years: Double,
        compounding: CompoundingFrequency = CompoundingFrequency.MONTHLY,
        timing: PaymentTiming = PaymentTiming.END,
    ): Double {
        val m = compounding.periodsPerYear.toDouble()
        val n = max(0.0, years * m)
        val i = annualRatePct / 100.0 / m
        val t = if (timing == PaymentTiming.BEGINNING) 1.0 else 0.0
        if (n == 0.0) return max(0.0, targetFv)
        if (abs(i) < 1e-12) return max(0.0, targetFv - pmt * n)
        val growth = (1.0 + i).pow(n)
        val fvPmt = pmt * ((growth - 1.0) / i) * (1.0 + i * t)
        return max(0.0, (targetFv - fvPmt) / growth)
    }

    fun calculatePayment(
        targetFv: Double,
        pv: Double,
        annualRatePct: Double,
        years: Double,
        compounding: CompoundingFrequency = CompoundingFrequency.MONTHLY,
        timing: PaymentTiming = PaymentTiming.END,
    ): Double {
        val m = compounding.periodsPerYear.toDouble()
        val n = max(0.0, years * m)
        val i = annualRatePct / 100.0 / m
        val t = if (timing == PaymentTiming.BEGINNING) 1.0 else 0.0
        if (n == 0.0) return 0.0
        if (abs(i) < 1e-12) return max(0.0, (targetFv - pv) / n)
        val growth = (1.0 + i).pow(n)
        val fvPv = pv * growth
        val annuity = ((growth - 1.0) / i) * (1.0 + i * t)
        if (abs(annuity) < 1e-12) return 0.0
        return max(0.0, (targetFv - fvPv) / annuity)
    }

    fun calculatePeriodsInYears(
        targetFv: Double,
        pv: Double,
        pmt: Double,
        annualRatePct: Double,
        compounding: CompoundingFrequency = CompoundingFrequency.MONTHLY,
        timing: PaymentTiming = PaymentTiming.END,
    ): Pair<Double, String?> {
        val m = compounding.periodsPerYear.toDouble()
        val i = annualRatePct / 100.0 / m
        val t = if (timing == PaymentTiming.BEGINNING) 1.0 else 0.0
        if (targetFv <= pv) return 0.0 to null
        if (abs(i) < 1e-12) {
            if (pmt <= 0.0) return 0.0 to "With 0% rate and 0 payment, target cannot be reached."
            return ((targetFv - pv) / pmt / m) to null
        }
        val adjPmt = pmt * (1.0 + i * t)
        if (pmt <= 0.0) {
            if (pv <= 0.0) return 0.0 to "Both principal and payment are zero."
            val n = ln(targetFv / pv) / ln(1.0 + i)
            return if (n.isFinite() && n >= 0.0) (n / m) to null else 0.0 to "Target unreachable."
        }
        val num = targetFv * i + adjPmt
        val den = pv * i + adjPmt
        if (den <= 0.0 || num / den <= 0.0) return 0.0 to "Cannot solve time horizon."
        val n = ln(num / den) / ln(1.0 + i)
        return if (n.isFinite() && n >= 0.0) (n / m) to null else 0.0 to "Cannot solve time horizon."
    }

    fun calculateAnnualRate(
        targetFv: Double,
        pv: Double,
        pmt: Double,
        years: Double,
        compounding: CompoundingFrequency = CompoundingFrequency.MONTHLY,
        timing: PaymentTiming = PaymentTiming.END,
    ): Pair<Double, String?> {
        val m = compounding.periodsPerYear.toDouble()
        val n = max(1.0, years * m)
        val t = if (timing == PaymentTiming.BEGINNING) 1.0 else 0.0
        val totalInvested = pv + pmt * n
        if (targetFv <= 0.0) return 0.0 to "Target Future Value must be > 0."
        if (abs(targetFv - totalInvested) < 1e-6) return 0.0 to null

        fun f(rateI: Double): Double {
            if (abs(rateI) < 1e-12) return pv + pmt * n - targetFv
            val g = (1.0 + rateI).pow(n)
            return pv * g + pmt * ((g - 1.0) / rateI) * (1.0 + rateI * t) - targetFv
        }

        var low = -0.95 / m
        var high = 5.0 / m
        var fLow = f(low)
        val fHigh = f(high)
        if (fLow * fHigh > 0.0) return 0.0 to "No feasible return rate found."

        for (iter in 0 until 100) {
            val mid = (low + high) / 2.0
            val fMid = f(mid)
            if (abs(fMid) < 1e-7 || high - low < 1e-9) {
                return roundTo(mid * m * 100.0, 4) to null
            }
            if (fLow * fMid < 0.0) {
                high = mid
            } else {
                low = mid
                fLow = fMid
            }
        }
        return roundTo(((low + high) / 2.0) * m * 100.0, 4) to null
    }

    fun generateTvmSchedule(
        pv: Double,
        pmt: Double,
        annualRatePct: Double,
        years: Double,
        compounding: CompoundingFrequency = CompoundingFrequency.MONTHLY,
        timing: PaymentTiming = PaymentTiming.END,
    ): List<TvmScheduleEntry> {
        val m = compounding.periodsPerYear
        val totalYears = min(100, max(1, ceil(years).toInt()))
        val periodicRate = annualRatePct / 100.0 / m
        val atBeginning = timing == PaymentTiming.BEGINNING

        val schedule = mutableListOf<TvmScheduleEntry>()
        var balance = max(0.0, pv)
        var cumContrib = pv
        var cumInterest = 0.0

        for (y in 1..totalYears) {
            val startBal = balance
            var yearContrib = 0.0
            var yearInt = 0.0
            for (p in 1..m) {
                if (atBeginning) {
                    balance += pmt
                    yearContrib += pmt
                    val interest = balance * periodicRate
                    balance += interest
                    yearInt += interest
                } else {
                    val interest = balance * periodicRate
                    balance += interest + pmt
                    yearContrib += pmt
                    yearInt += interest
                }
            }
            cumContrib += yearContrib
            cumInterest += yearInt
            schedule.add(
                TvmScheduleEntry(
                    year = y,
                    period = y * m,
                    startBalance = startBal,
                    contributions = yearContrib,
                    interestEarned = yearInt,
                    endBalance = balance,
                    totalContributionsToDate = cumContrib,
                    totalInterestToDate = cumInterest,
                ),
            )
        }
        return schedule
    }

    fun calculateTVM(
        mode: TvmSolveMode = TvmSolveMode.FV,
        presentValue: Double = 0.0,
        payment: Double = 0.0,
        annualRatePct: Double = 8.0,
        years: Double = 10.0,
        targetFutureValue: Double = 0.0,
        compounding: CompoundingFrequency = CompoundingFrequency.MONTHLY,
        timing: PaymentTiming = PaymentTiming.END,
    ): TvmCalculationResult {
        val m = compounding.periodsPerYear
        var pv = max(0.0, presentValue)
        var pmt = max(0.0, payment)
        var rate = max(0.0, annualRatePct)
        var yrs = max(0.0, years)
        var fv = max(0.0, targetFutureValue)
        var isValid = true
        var errorMessage: String? = null

        when (mode) {
            TvmSolveMode.FV -> fv = calculateFutureValue(pv, pmt, rate, yrs, compounding, timing)
            TvmSolveMode.PMT -> {
                if (yrs <= 0.0) {
                    isValid = false
                    errorMessage = "Horizon must be > 0 years."
                    pmt = 0.0
                } else {
                    pmt = calculatePayment(fv, pv, rate, yrs, compounding, timing)
                }
            }
            TvmSolveMode.PV -> {
                pv = if (yrs <= 0.0) fv else calculatePresentValue(fv, pmt, rate, yrs, compounding, timing)
            }
            TvmSolveMode.N -> {
                val (solvedYrs, err) = calculatePeriodsInYears(fv, pv, pmt, rate, compounding, timing)
                yrs = solvedYrs
                if (err != null) {
                    isValid = false
                    errorMessage = err
                }
            }
            TvmSolveMode.RATE -> {
                if (yrs <= 0.0) {
                    isValid = false
                    errorMessage = "Horizon must be > 0 years."
                    rate = 0.0
                } else {
                    val (solvedRate, err) = calculateAnnualRate(fv, pv, pmt, yrs, compounding, timing)
                    rate = solvedRate
                    if (err != null) {
                        isValid = false
                        errorMessage = err
                    }
                }
            }
        }

        val totalPeriods = ceil(yrs * m).toInt()
        val totalContributions = pmt * totalPeriods
        val totalInvested = pv + totalContributions
        val totalInterest = max(0.0, fv - totalInvested)
        val ear = ((1.0 + rate / 100.0 / m).pow(m) - 1.0) * 100.0
        val multiplier = if (totalInvested > 0.0) fv / totalInvested else if (fv > 0.0) 1.0 else 0.0
        val schedule = if (isValid && yrs > 0.0) generateTvmSchedule(pv, pmt, rate, yrs, compounding, timing) else emptyList()

        return TvmCalculationResult(
            mode = mode,
            futureValue = roundTo(fv, 2),
            presentValue = roundTo(pv, 2),
            payment = roundTo(pmt, 2),
            annualRatePct = roundTo(rate, 4),
            years = roundTo(yrs, 2),
            compounding = compounding,
            totalPeriods = totalPeriods,
            totalPrincipal = roundTo(pv, 2),
            totalContributions = roundTo(totalContributions, 2),
            totalInvested = roundTo(totalInvested, 2),
            totalInterestEarned = roundTo(totalInterest, 2),
            effectiveAnnualRatePct = roundTo(ear, 4),
            multiplier = roundTo(multiplier, 2),
            schedule = schedule,
            isValid = isValid,
            errorMessage = errorMessage,
        )
    }

    // ── Rebalance Planner ────────────────────────────────────────────────

    fun equalWeights(symbols: List<String>): Map<String, Double> {
        if (symbols.isEmpty()) return emptyMap()
        val count = symbols.size
        val base = floor((100.0 / count) * 100.0) / 100.0
        val remainder = roundTo(100.0 - base * count, 2)
        return symbols.mapIndexed { idx, sym ->
            val w = if (idx == count - 1) roundTo(base + remainder, 2) else base
            sym to w
        }.toMap()
    }

    fun calculateRebalance(
        positions: List<PortfolioPosition>,
        targetPercents: Map<String, Double>,
        mode: RebalanceMode = RebalanceMode.STANDARD,
        cashDeposit: Double = 0.0,
    ): RebalancePlanSummary {
        val totalCurrent = positions.sumOf { max(0.0, it.holdingValue) }
        val targetSum = positions.sumOf { max(0.0, targetPercents[it.symbol] ?: 0.0) }
        val isValid = positions.isEmpty() || abs(targetSum - 100.0) <= 0.1

        val results = mutableListOf<RebalanceItemResult>()
        var totalBuy = 0.0
        var totalSell = 0.0
        var cashRequired = 0.0
        var totalTarget = totalCurrent

        when (mode) {
            RebalanceMode.STANDARD -> {
                for (pos in positions) {
                    val targetPct = max(0.0, targetPercents[pos.symbol] ?: 0.0)
                    val targetVal = (targetPct / 100.0) * totalCurrent
                    val delta = targetVal - pos.holdingValue
                    val currentPct = if (totalCurrent > 0.0) (pos.holdingValue / totalCurrent) * 100.0 else 0.0
                    val action = when {
                        delta > 0.01 -> {
                            totalBuy += delta
                            "BUY"
                        }
                        delta < -0.01 -> {
                            totalSell += abs(delta)
                            "SELL"
                        }
                        else -> "BALANCED"
                    }
                    val deltaShares = if (pos.currentPrice > 0.0 && action != "BALANCED") delta / pos.currentPrice else 0.0
                    results.add(
                        RebalanceItemResult(
                            symbol = pos.symbol,
                            displaySymbol = pos.displaySymbol,
                            assetType = pos.assetType,
                            currentValue = pos.holdingValue,
                            currentPrice = pos.currentPrice,
                            currentPercent = currentPct,
                            targetPercent = targetPct,
                            targetValue = targetVal,
                            deltaValue = delta,
                            deltaShares = deltaShares,
                            action = action,
                        ),
                    )
                }
            }

            RebalanceMode.NO_SELL_MIN_INFLOW -> {
                var maxRequiredTotal = totalCurrent
                for (pos in positions) {
                    val targetPct = max(0.0, targetPercents[pos.symbol] ?: 0.0)
                    if (targetPct > 0.0) {
                        val req = pos.holdingValue / (targetPct / 100.0)
                        if (req > maxRequiredTotal) maxRequiredTotal = req
                    }
                }
                cashRequired = max(0.0, maxRequiredTotal - totalCurrent)
                totalTarget = maxRequiredTotal
                for (pos in positions) {
                    val targetPct = max(0.0, targetPercents[pos.symbol] ?: 0.0)
                    val targetVal = (targetPct / 100.0) * maxRequiredTotal
                    val delta = max(0.0, targetVal - pos.holdingValue)
                    val currentPct = if (totalCurrent > 0.0) (pos.holdingValue / totalCurrent) * 100.0 else 0.0
                    val action = if (delta >= 0.01) {
                        totalBuy += delta
                        "BUY"
                    } else {
                        "BALANCED"
                    }
                    val deltaShares = if (pos.currentPrice > 0.0 && action == "BUY") delta / pos.currentPrice else 0.0
                    results.add(
                        RebalanceItemResult(
                            symbol = pos.symbol,
                            displaySymbol = pos.displaySymbol,
                            assetType = pos.assetType,
                            currentValue = pos.holdingValue,
                            currentPrice = pos.currentPrice,
                            currentPercent = currentPct,
                            targetPercent = targetPct,
                            targetValue = targetVal,
                            deltaValue = delta,
                            deltaShares = deltaShares,
                            action = action,
                        ),
                    )
                }
            }

            RebalanceMode.NO_SELL_CASH_DEPOSIT -> {
                val deposit = max(0.0, cashDeposit)
                val targetPool = totalCurrent + deposit
                val deficits = positions.associate { pos ->
                    val targetPct = max(0.0, targetPercents[pos.symbol] ?: 0.0)
                    val ideal = (targetPct / 100.0) * targetPool
                    pos.symbol to max(0.0, ideal - pos.holdingValue)
                }
                val totalDeficit = deficits.values.sum()
                for (pos in positions) {
                    val targetPct = max(0.0, targetPercents[pos.symbol] ?: 0.0)
                    val deficit = deficits[pos.symbol] ?: 0.0
                    val buyAmt = if (totalDeficit > 0.0 && deposit > 0.0) {
                        if (totalDeficit <= deposit) {
                            deficit + (targetPct / 100.0) * (deposit - totalDeficit)
                        } else {
                            deposit * (deficit / totalDeficit)
                        }
                    } else {
                        0.0
                    }
                    val action = if (buyAmt >= 0.01) {
                        totalBuy += buyAmt
                        "BUY"
                    } else {
                        "BALANCED"
                    }
                    val deltaShares = if (pos.currentPrice > 0.0 && action == "BUY") buyAmt / pos.currentPrice else 0.0
                    val currentPct = if (totalCurrent > 0.0) (pos.holdingValue / totalCurrent) * 100.0 else 0.0
                    results.add(
                        RebalanceItemResult(
                            symbol = pos.symbol,
                            displaySymbol = pos.displaySymbol,
                            assetType = pos.assetType,
                            currentValue = pos.holdingValue,
                            currentPrice = pos.currentPrice,
                            currentPercent = currentPct,
                            targetPercent = targetPct,
                            targetValue = pos.holdingValue + buyAmt,
                            deltaValue = buyAmt,
                            deltaShares = deltaShares,
                            action = action,
                        ),
                    )
                }
                cashRequired = totalBuy
                totalTarget = totalCurrent + totalBuy
            }
        }

        return RebalancePlanSummary(
            mode = mode,
            totalCurrentValue = totalCurrent,
            totalTargetValue = totalTarget,
            totalBuyAmount = totalBuy,
            totalSellAmount = totalSell,
            cashRequired = cashRequired,
            items = results,
            isValid = isValid,
            errorMessage = if (isValid) null else "Target percentages must sum to 100% (currently ${roundTo(targetSum, 1)}%).",
        )
    }
}
