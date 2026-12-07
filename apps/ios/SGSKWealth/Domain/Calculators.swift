import Foundation

// MARK: - Average Cost Simulator

public enum TradeAction: String, CaseIterable, Sendable {
    case buy = "BUY"
    case sell = "SELL"
}

public struct PositionSnapshot: Sendable {
    public let totalShares: Double
    public let totalCost: Double
    public let averageCost: Double
    public let currentPrice: Double

    public var holdingValue: Double { totalShares * currentPrice }
    public var unrealizedPL: Double { totalShares > 0 && currentPrice > 0 ? holdingValue - totalCost : 0 }
    public var unrealizedPLPercent: Double { totalCost > 0 ? (unrealizedPL / totalCost) * 100 : 0 }

    public init(totalShares: Double, totalCost: Double, averageCost: Double? = nil, currentPrice: Double) {
        self.totalShares = max(0, totalShares)
        self.totalCost = max(0, totalCost)
        self.averageCost = averageCost ?? (totalShares > 0 ? totalCost / totalShares : 0)
        self.currentPrice = max(0, currentPrice)
    }
}

public struct SimulatedTradeStep: Identifiable, Sendable {
    public let id: UUID
    public var action: TradeAction
    public var shares: Double
    public var price: Double
    public var feePercent: Double

    public init(id: UUID = UUID(), action: TradeAction = .buy, shares: Double, price: Double, feePercent: Double = 0) {
        self.id = id
        self.action = action
        self.shares = shares
        self.price = price
        self.feePercent = feePercent
    }
}

public struct AvgCostSimulationResult: Sendable {
    public let totalShares: Double
    public let averageCost: Double
    public let totalCost: Double
    public let holdingValue: Double
    public let unrealizedPL: Double
    public let unrealizedPLPercent: Double
    public let realizedPL: Double
    public let totalOutlay: Double
    public let totalProceeds: Double
    public let totalFees: Double
    public let deltaAverageCost: Double
    public let deltaAverageCostPercent: Double
    public let breakevenDistanceSimulated: Double
}

public struct TargetAvgCostGoalResult: Sendable {
    public let isValid: Bool
    public let errorMessage: String?
    public let requiredShares: Double
    public let requiredCapital: Double
    public let feeAmount: Double
    public let totalOutlay: Double
    public let newTotalShares: Double
    public let newTotalCost: Double
    public let achievedAvgCost: Double
}

// MARK: - TVM Compounding Calculator

public enum CompoundingFrequency: String, CaseIterable, Identifiable, Sendable {
    case daily, weekly, biweekly, semimonthly, monthly, quarterly, semiannually, annually

    public var id: String { rawValue }

    public var periodsPerYear: Double {
        switch self {
        case .daily: return 365
        case .weekly: return 52
        case .biweekly: return 26
        case .semimonthly: return 24
        case .monthly: return 12
        case .quarterly: return 4
        case .semiannually: return 2
        case .annually: return 1
        }
    }

    public var label: String {
        switch self {
        case .daily: return "Daily (365/yr)"
        case .weekly: return "Weekly (52/yr)"
        case .biweekly: return "Biweekly (26/yr)"
        case .semimonthly: return "Semimonthly (24/yr)"
        case .monthly: return "Monthly (12/yr)"
        case .quarterly: return "Quarterly (4/yr)"
        case .semiannually: return "Semiannually (2/yr)"
        case .annually: return "Annually (1/yr)"
        }
    }
}

public enum PaymentTiming: String, CaseIterable, Sendable {
    case end
    case beginning
}

public enum TvmSolveMode: String, CaseIterable, Identifiable, Sendable {
    case fv = "FV"
    case pmt = "PMT"
    case pv = "PV"
    case n = "N"
    case rate = "RATE"

    public var id: String { rawValue }
}

public struct TvmScheduleEntry: Identifiable, Sendable {
    public var id: Int { year }
    public let year: Int
    public let startBalance: Double
    public let contributions: Double
    public let interestEarned: Double
    public let endBalance: Double
    public let totalContributionsToDate: Double
    public let totalInterestToDate: Double
}

public struct TvmResult: Sendable {
    public let mode: TvmSolveMode
    public let futureValue: Double
    public let presentValue: Double
    public let payment: Double
    public let annualRatePct: Double
    public let years: Double
    public let totalInvested: Double
    public let totalInterestEarned: Double
    public let effectiveAnnualRatePct: Double
    public let multiplier: Double
    public let schedule: [TvmScheduleEntry]
    public let isValid: Bool
    public let errorMessage: String?
}

// MARK: - Rebalance Planner

public enum RebalanceMode: String, CaseIterable, Sendable {
    case standard = "standard"
    case noSellMinInflow = "min-inflow"
    case noSellCashDeposit = "cash-deposit"
}

public struct RebalanceInputPosition: Sendable {
    public let symbol: String
    public let displaySymbol: String
    public let currentValue: Double
    public let currentPrice: Double
    public let targetPercent: Double

    public init(symbol: String, displaySymbol: String? = nil, currentValue: Double, currentPrice: Double, targetPercent: Double) {
        self.symbol = symbol
        self.displaySymbol = displaySymbol ?? SgskFormatters.displaySymbol(symbol)
        self.currentValue = max(0, currentValue)
        self.currentPrice = max(0, currentPrice)
        self.targetPercent = max(0, targetPercent)
    }
}

public struct RebalanceOrder: Identifiable, Sendable {
    public var id: String { "\(action)-\(symbol)" }
    public let symbol: String
    public let displaySymbol: String
    public let action: String // BUY, SELL, BALANCED
    public let currentValue: Double
    public let targetValue: Double
    public let deltaValue: Double
    public let deltaShares: Double
    public let currentPercent: Double
    public let targetPercent: Double
}

public struct RebalancePlanOutput: Sendable {
    public let totalCurrentValue: Double
    public let totalTargetValue: Double
    public let totalBuyAmount: Double
    public let totalSellAmount: Double
    public let cashContribution: Double
    public let isValid: Bool
    public let orders: [RebalanceOrder]
}

// MARK: - Calculators Engine

public enum SgskCalculators {
    // MARK: Avg Cost

    public static func simulateAvgCost(initial: PositionSnapshot, steps: [SimulatedTradeStep]) -> AvgCostSimulationResult {
        var curShares = max(0, initial.totalShares)
        var curCost = max(0, initial.totalCost)
        var curAvg = curShares > 0 ? curCost / curShares : initial.averageCost

        var totalOutlay: Double = 0
        var totalProceeds: Double = 0
        var totalFees: Double = 0
        var realizedPL: Double = 0

        for step in steps {
            let feePct = max(0, step.feePercent)
            let shares = max(0, step.shares)
            let price = max(0, step.price)
            guard shares > 0, price > 0 else { continue }

            switch step.action {
            case .buy:
                let gross = shares * price
                let feeAmt = gross * (feePct / 100)
                let stepCost = gross + feeAmt
                curShares += shares
                curCost += stepCost
                curAvg = curShares > 0 ? curCost / curShares : 0
                totalOutlay += stepCost
                totalFees += feeAmt
            case .sell:
                let sellShares = min(shares, curShares)
                guard sellShares > 0 else { continue }
                let gross = sellShares * price
                let feeAmt = gross * (feePct / 100)
                let netProceeds = gross - feeAmt
                let costOfSold = sellShares * curAvg
                realizedPL += netProceeds - costOfSold
                curShares -= sellShares
                curCost = max(0, curCost - costOfSold)
                curAvg = curShares > 0 ? curCost / curShares : 0
                totalProceeds += netProceeds
                totalFees += feeAmt
            }
        }

        let holdingValue = curShares * initial.currentPrice
        let unrealizedPL = curShares > 0 && initial.currentPrice > 0 ? holdingValue - curCost : 0
        let unrealizedPLPct = curCost > 0 ? (unrealizedPL / curCost) * 100 : 0
        let deltaAvg = curAvg - initial.averageCost
        let deltaAvgPct = initial.averageCost > 0 ? (deltaAvg / initial.averageCost) * 100 : 0
        let breakevenDist = initial.currentPrice > 0 ? ((curAvg - initial.currentPrice) / initial.currentPrice) * 100 : 0

        return AvgCostSimulationResult(
            totalShares: curShares,
            averageCost: curAvg,
            totalCost: curCost,
            holdingValue: holdingValue,
            unrealizedPL: unrealizedPL,
            unrealizedPLPercent: unrealizedPLPct,
            realizedPL: realizedPL,
            totalOutlay: totalOutlay,
            totalProceeds: totalProceeds,
            totalFees: totalFees,
            deltaAverageCost: deltaAvg,
            deltaAverageCostPercent: deltaAvgPct,
            breakevenDistanceSimulated: breakevenDist
        )
    }

    public static func solveTargetAvgCostGoal(
        currentShares: Double,
        currentAvgCost: Double,
        targetAvgCost: Double,
        purchasePrice: Double,
        feePercent: Double = 0
    ) -> TargetAvgCostGoalResult {
        let feePct = max(0, feePercent)
        if currentShares < 0 || currentAvgCost < 0 || targetAvgCost <= 0 || purchasePrice <= 0 {
            return TargetAvgCostGoalResult(isValid: false, errorMessage: "Enter valid positive values.", requiredShares: 0, requiredCapital: 0, feeAmount: 0, totalOutlay: 0, newTotalShares: 0, newTotalCost: 0, achievedAvgCost: 0)
        }

        let effectivePrice = purchasePrice * (1 + feePct / 100)
        if currentShares == 0 {
            return TargetAvgCostGoalResult(isValid: true, errorMessage: nil, requiredShares: 1, requiredCapital: purchasePrice, feeAmount: purchasePrice * (feePct / 100), totalOutlay: effectivePrice, newTotalShares: 1, newTotalCost: effectivePrice, achievedAvgCost: effectivePrice)
        }

        if targetAvgCost < currentAvgCost && effectivePrice >= targetAvgCost {
            return TargetAvgCostGoalResult(isValid: false, errorMessage: "Effective purchase price must be below target average cost to average down.", requiredShares: 0, requiredCapital: 0, feeAmount: 0, totalOutlay: 0, newTotalShares: 0, newTotalCost: 0, achievedAvgCost: 0)
        }
        if targetAvgCost > currentAvgCost && effectivePrice <= targetAvgCost {
            return TargetAvgCostGoalResult(isValid: false, errorMessage: "Effective purchase price must be above target average cost to average up.", requiredShares: 0, requiredCapital: 0, feeAmount: 0, totalOutlay: 0, newTotalShares: 0, newTotalCost: 0, achievedAvgCost: 0)
        }
        if abs(targetAvgCost - currentAvgCost) < 0.0001 {
            return TargetAvgCostGoalResult(isValid: true, errorMessage: nil, requiredShares: 0, requiredCapital: 0, feeAmount: 0, totalOutlay: 0, newTotalShares: currentShares, newTotalCost: currentShares * currentAvgCost, achievedAvgCost: currentAvgCost)
        }

        let numerator = currentShares * (currentAvgCost - targetAvgCost)
        let denominator = targetAvgCost - effectivePrice
        guard abs(denominator) >= 1e-6 else {
            return TargetAvgCostGoalResult(isValid: false, errorMessage: "Cannot divide by zero.", requiredShares: 0, requiredCapital: 0, feeAmount: 0, totalOutlay: 0, newTotalShares: 0, newTotalCost: 0, achievedAvgCost: 0)
        }

        let requiredShares = numerator / denominator
        guard requiredShares >= 0 && requiredShares.isFinite else {
            return TargetAvgCostGoalResult(isValid: false, errorMessage: "No feasible solution found.", requiredShares: 0, requiredCapital: 0, feeAmount: 0, totalOutlay: 0, newTotalShares: 0, newTotalCost: 0, achievedAvgCost: 0)
        }

        let requiredCapital = requiredShares * purchasePrice
        let feeAmt = requiredCapital * (feePct / 100)
        let totalOutlay = requiredCapital + feeAmt
        let newTotalShares = currentShares + requiredShares
        let newTotalCost = currentShares * currentAvgCost + totalOutlay
        let achievedAvg = newTotalShares > 0 ? newTotalCost / newTotalShares : 0

        return TargetAvgCostGoalResult(
            isValid: true,
            errorMessage: nil,
            requiredShares: requiredShares,
            requiredCapital: requiredCapital,
            feeAmount: feeAmt,
            totalOutlay: totalOutlay,
            newTotalShares: newTotalShares,
            newTotalCost: newTotalCost,
            achievedAvgCost: achievedAvg
        )
    }

    // MARK: TVM

    public static func calculateFutureValue(
        pv: Double,
        pmt: Double,
        annualRatePct: Double,
        years: Double,
        compounding: CompoundingFrequency = .monthly,
        timing: PaymentTiming = .end
    ) -> Double {
        let m = compounding.periodsPerYear
        let n = max(0, years * m)
        let i = annualRatePct / 100 / m
        let t: Double = timing == .beginning ? 1 : 0
        if n == 0 { return max(0, pv) }
        if abs(i) < 1e-12 { return max(0, pv + pmt * n) }
        let growth = pow(1 + i, n)
        let fvPv = pv * growth
        let fvPmt = pmt * ((growth - 1) / i) * (1 + i * t)
        return max(0, fvPv + fvPmt)
    }

    public static func calculatePresentValue(
        targetFv: Double,
        pmt: Double,
        annualRatePct: Double,
        years: Double,
        compounding: CompoundingFrequency = .monthly,
        timing: PaymentTiming = .end
    ) -> Double {
        let m = compounding.periodsPerYear
        let n = max(0, years * m)
        let i = annualRatePct / 100 / m
        let t: Double = timing == .beginning ? 1 : 0
        if n == 0 { return max(0, targetFv) }
        if abs(i) < 1e-12 { return max(0, targetFv - pmt * n) }
        let growth = pow(1 + i, n)
        let fvPmt = pmt * ((growth - 1) / i) * (1 + i * t)
        return max(0, (targetFv - fvPmt) / growth)
    }

    public static func calculatePayment(
        targetFv: Double,
        pv: Double,
        annualRatePct: Double,
        years: Double,
        compounding: CompoundingFrequency = .monthly,
        timing: PaymentTiming = .end
    ) -> Double {
        let m = compounding.periodsPerYear
        let n = max(0, years * m)
        let i = annualRatePct / 100 / m
        let t: Double = timing == .beginning ? 1 : 0
        if n == 0 { return 0 }
        if abs(i) < 1e-12 { return max(0, (targetFv - pv) / n) }
        let growth = pow(1 + i, n)
        let fvPv = pv * growth
        let annuity = ((growth - 1) / i) * (1 + i * t)
        guard abs(annuity) >= 1e-12 else { return 0 }
        return max(0, (targetFv - fvPv) / annuity)
    }

    public static func calculateTVM(
        mode: TvmSolveMode,
        presentValue: Double,
        payment: Double,
        annualRatePct: Double,
        years: Double,
        targetFutureValue: Double,
        compounding: CompoundingFrequency = .monthly,
        timing: PaymentTiming = .end
    ) -> TvmResult {
        let m = compounding.periodsPerYear
        var pv = max(0, presentValue)
        var pmt = max(0, payment)
        var rate = max(0, annualRatePct)
        var yrs = max(0, years)
        var fv = max(0, targetFutureValue)
        var isValid = true
        var errorMessage: String?

        switch mode {
        case .fv:
            fv = calculateFutureValue(pv: pv, pmt: pmt, annualRatePct: rate, years: yrs, compounding: compounding, timing: timing)
        case .pmt:
            if yrs <= 0 {
                isValid = false
                errorMessage = "Investment horizon must be greater than 0 years."
                pmt = 0
            } else {
                pmt = calculatePayment(targetFv: fv, pv: pv, annualRatePct: rate, years: yrs, compounding: compounding, timing: timing)
            }
        case .pv:
            pv = yrs <= 0 ? fv : calculatePresentValue(targetFv: fv, pmt: pmt, annualRatePct: rate, years: yrs, compounding: compounding, timing: timing)
        case .n:
            let i = rate / 100 / m
            let t: Double = timing == .beginning ? 1 : 0
            if fv <= pv {
                yrs = 0
            } else if abs(i) < 1e-12 {
                if pmt <= 0 {
                    isValid = false
                    errorMessage = "With 0% rate and 0 payment, target cannot be reached."
                } else {
                    yrs = ((fv - pv) / pmt) / m
                }
            } else if pmt <= 0 {
                if pv <= 0 {
                    isValid = false
                    errorMessage = "Starting principal and payment cannot both be zero."
                } else {
                    let n = log(fv / pv) / log(1 + i)
                    yrs = n.isFinite && n >= 0 ? n / m : 0
                    if !n.isFinite || n < 0 { isValid = false; errorMessage = "Target unreachable." }
                }
            } else {
                let adjPmt = pmt * (1 + i * t)
                let num = fv * i + adjPmt
                let den = pv * i + adjPmt
                if den <= 0 || num / den <= 0 {
                    isValid = false
                    errorMessage = "Cannot solve time horizon with given inputs."
                } else {
                    let n = log(num / den) / log(1 + i)
                    yrs = n.isFinite && n >= 0 ? n / m : 0
                }
            }
        case .rate:
            if yrs <= 0 {
                isValid = false
                errorMessage = "Investment horizon must be greater than 0 years."
                rate = 0
            } else {
                // Bisection solver matching tvm-calculator.utils.ts
                let n = max(1, yrs * m)
                let t: Double = timing == .beginning ? 1 : 0
                func f(_ r: Double) -> Double {
                    if abs(r) < 1e-12 { return pv + pmt * n - fv }
                    let g = pow(1 + r, n)
                    return pv * g + pmt * ((g - 1) / r) * (1 + r * t) - fv
                }
                var low = -0.95 / m
                var high = 5.0 / m
                var fLow = f(low)
                let fHigh = f(high)
                if fLow * fHigh > 0 {
                    isValid = false
                    errorMessage = "No feasible return rate found."
                    rate = 0
                } else {
                    for _ in 0..<100 {
                        let mid = (low + high) / 2
                        let fMid = f(mid)
                        if abs(fMid) < 1e-7 || (high - low) < 1e-9 {
                            low = mid; high = mid; break
                        }
                        if fLow * fMid < 0 {
                            high = mid
                        } else {
                            low = mid; fLow = fMid
                        }
                    }
                    rate = ((low + high) / 2) * m * 100
                }
            }
        }

        let totalPeriods = ceil(yrs * m)
        let totalInvested = pv + pmt * totalPeriods
        let totalInterest = max(0, fv - totalInvested)
        let periodicRate = rate / 100 / m
        let ear = (pow(1 + periodicRate, m) - 1) * 100
        let multiplier = totalInvested > 0 ? fv / totalInvested : (fv > 0 ? 1 : 0)

        var schedule: [TvmScheduleEntry] = []
        if isValid && yrs > 0 {
            let totalYears = min(100, max(1, Int(ceil(yrs))))
            let periodsInt = Int(m)
            var bal = pv
            var cumContrib = pv
            var cumInterest: Double = 0
            for y in 1...totalYears {
                let startBal = bal
                var yrContrib: Double = 0
                var yrInterest: Double = 0
                for _ in 1...periodsInt {
                    if timing == .beginning {
                        bal += pmt
                        yrContrib += pmt
                        let interest = bal * periodicRate
                        bal += interest
                        yrInterest += interest
                    } else {
                        let interest = bal * periodicRate
                        bal += interest + pmt
                        yrContrib += pmt
                        yrInterest += interest
                    }
                }
                cumContrib += yrContrib
                cumInterest += yrInterest
                schedule.append(
                    TvmScheduleEntry(
                        year: y,
                        startBalance: startBal,
                        contributions: yrContrib,
                        interestEarned: yrInterest,
                        endBalance: bal,
                        totalContributionsToDate: cumContrib,
                        totalInterestToDate: cumInterest
                    )
                )
            }
        }

        return TvmResult(
            mode: mode,
            futureValue: (fv * 100).rounded() / 100,
            presentValue: (pv * 100).rounded() / 100,
            payment: (pmt * 100).rounded() / 100,
            annualRatePct: (rate * 10000).rounded() / 10000,
            years: (yrs * 100).rounded() / 100,
            totalInvested: (totalInvested * 100).rounded() / 100,
            totalInterestEarned: (totalInterest * 100).rounded() / 100,
            effectiveAnnualRatePct: (ear * 10000).rounded() / 10000,
            multiplier: (multiplier * 100).rounded() / 100,
            schedule: schedule,
            isValid: isValid,
            errorMessage: errorMessage
        )
    }

    // MARK: Rebalance Planner

    public static func calculateRebalance(
        positions: [RebalanceInputPosition],
        mode: RebalanceMode,
        customCashDeposit: Double = 0
    ) -> RebalancePlanOutput {
        let totalCurrent = positions.reduce(0) { $0 + $1.currentValue }
        let targetSum = positions.reduce(0) { $0 + $1.targetPercent }
        let isValid = positions.isEmpty || abs(targetSum - 100) <= 0.1

        var orders: [RebalanceOrder] = []
        var totalBuy: Double = 0
        var totalSell: Double = 0
        var cashContribution: Double = 0
        var totalTarget = totalCurrent

        switch mode {
        case .standard:
            for p in positions {
                let targetVal = (p.targetPercent / 100) * totalCurrent
                let delta = targetVal - p.currentValue
                let action = delta > 0.01 ? "BUY" : (delta < -0.01 ? "SELL" : "BALANCED")
                if delta > 0.01 { totalBuy += delta }
                if delta < -0.01 { totalSell += abs(delta) }
                let deltaShares = p.currentPrice > 0 ? delta / p.currentPrice : 0
                orders.append(
                    RebalanceOrder(
                        symbol: p.symbol,
                        displaySymbol: p.displaySymbol,
                        action: action,
                        currentValue: p.currentValue,
                        targetValue: targetVal,
                        deltaValue: delta,
                        deltaShares: deltaShares,
                        currentPercent: totalCurrent > 0 ? (p.currentValue / totalCurrent) * 100 : 0,
                        targetPercent: p.targetPercent
                    )
                )
            }

        case .noSellMinInflow:
            var maxRequired = totalCurrent
            for p in positions where p.targetPercent > 0 {
                let req = p.currentValue / (p.targetPercent / 100)
                if req > maxRequired { maxRequired = req }
            }
            cashContribution = max(0, maxRequired - totalCurrent)
            totalTarget = maxRequired
            for p in positions {
                let targetVal = (p.targetPercent / 100) * maxRequired
                let delta = max(0, targetVal - p.currentValue)
                let action = delta >= 0.01 ? "BUY" : "BALANCED"
                totalBuy += delta
                let deltaShares = delta >= 0.01 && p.currentPrice > 0 ? delta / p.currentPrice : 0
                orders.append(
                    RebalanceOrder(
                        symbol: p.symbol,
                        displaySymbol: p.displaySymbol,
                        action: action,
                        currentValue: p.currentValue,
                        targetValue: targetVal,
                        deltaValue: delta,
                        deltaShares: deltaShares,
                        currentPercent: totalCurrent > 0 ? (p.currentValue / totalCurrent) * 100 : 0,
                        targetPercent: p.targetPercent
                    )
                )
            }

        case .noSellCashDeposit:
            let deposit = max(0, customCashDeposit)
            totalTarget = totalCurrent + deposit
            let deficits = positions.map { p -> Double in
                let ideal = (p.targetPercent / 100) * totalTarget
                return max(0, ideal - p.currentValue)
            }
            let totalDeficit = deficits.reduce(0, +)
            for (idx, p) in positions.enumerated() {
                let def = deficits[idx]
                var buyAmt: Double = 0
                if totalDeficit > 0 && deposit > 0 {
                    if totalDeficit <= deposit {
                        let surplus = deposit - totalDeficit
                        buyAmt = def + (p.targetPercent / 100) * surplus
                    } else {
                        buyAmt = deposit * (def / totalDeficit)
                    }
                }
                totalBuy += buyAmt
                cashContribution += buyAmt
                let action = buyAmt >= 0.01 ? "BUY" : "BALANCED"
                let deltaShares = buyAmt >= 0.01 && p.currentPrice > 0 ? buyAmt / p.currentPrice : 0
                orders.append(
                    RebalanceOrder(
                        symbol: p.symbol,
                        displaySymbol: p.displaySymbol,
                        action: action,
                        currentValue: p.currentValue,
                        targetValue: p.currentValue + buyAmt,
                        deltaValue: buyAmt,
                        deltaShares: deltaShares,
                        currentPercent: totalCurrent > 0 ? (p.currentValue / totalCurrent) * 100 : 0,
                        targetPercent: p.targetPercent
                    )
                )
            }
        }

        return RebalancePlanOutput(
            totalCurrentValue: totalCurrent,
            totalTargetValue: totalTarget,
            totalBuyAmount: totalBuy,
            totalSellAmount: totalSell,
            cashContribution: cashContribution,
            isValid: isValid,
            orders: orders
        )
    }
}
