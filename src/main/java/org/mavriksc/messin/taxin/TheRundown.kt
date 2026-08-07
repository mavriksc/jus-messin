package org.mavriksc.messin.taxin

import kotlin.math.min

/**
 * Small, deliberately synthetic tax-revenue model.
 *
 * The demographic values are seed data for experimenting with schedules, not
 * claims about current Census or Federal Reserve estimates. Replace
 * [syntheticPopulation] and [seedDemographics] with sourced data when the
 * schedule design is ready for a real forecast.
 */
data class TaxBracket(
    val upperBound: Double?,
    val marginalRate: Double,
)

data class TaxSchedule(
    val name: String,
    val incomeBrackets: List<TaxBracket>,
    val netWorthBrackets: List<TaxBracket> = emptyList(),
) {
    init {
        require(incomeBrackets.isNotEmpty()) { "An income schedule needs at least one bracket" }
        require(incomeBrackets.last().upperBound == null) { "The final income bracket must be open-ended" }
        require(netWorthBrackets.isEmpty() || netWorthBrackets.last().upperBound == null) {
            "The final net-worth bracket must be open-ended"
        }
        listOf(incomeBrackets, netWorthBrackets).forEach { brackets ->
            brackets.filter { it.upperBound != null }.zipWithNext { left, right ->
                require(left.upperBound!! < right.upperBound!!) { "Bracket bounds must be strictly increasing" }
            }
        }
        (incomeBrackets + netWorthBrackets).forEach { bracket ->
            require(bracket.marginalRate in 0.0..1.0) { "Tax rates must be between 0 and 1" }
            require(bracket.upperBound == null || bracket.upperBound >= 0.0) {
                "Bracket bounds cannot be negative"
            }
        }
    }
}

/** Piecewise-linear in log income, so each large-income interval is visible. */
fun avoidanceRateForIncome(annualIncome: Double): Double {
    require(annualIncome >= 0.0) { "Income cannot be negative" }
    val anchors = listOf(
        500_000.0 to .03,
        5_000_000.0 to .08,
        20_000_000.0 to .20,
        500_000_000.0 to .90,
    )
    if (annualIncome <= anchors.first().first) return anchors.first().second
    if (annualIncome >= anchors.last().first) return anchors.last().second
    val (lower, upper) = anchors.zipWithNext().first { (_, right) -> annualIncome <= right.first }
    val position = (kotlin.math.log10(annualIncome) - kotlin.math.log10(lower.first)) /
        (kotlin.math.log10(upper.first) - kotlin.math.log10(lower.first))
    return lower.second + position * (upper.second - lower.second)
}

data class DemographicSegment(
    val name: String,
    val populationShare: Double,
    val annualIncome: Double,
    val netWorth: Double,
    val avoidanceRate: Double = avoidanceRateForIncome(annualIncome),
)

data class SegmentProjection(
    val segment: DemographicSegment,
    val people: Long,
    val grossIncomeTaxPerPerson: Double,
    val grossNetWorthTaxPerPerson: Double,
    val collectedIncomeTaxPerPerson: Double,
    val collectedNetWorthTaxPerPerson: Double,
    val projectedRevenue: Double,
) {
    val grossTaxPerPerson: Double get() = grossIncomeTaxPerPerson + grossNetWorthTaxPerPerson
    val collectedTaxPerPerson: Double
        get() = collectedIncomeTaxPerPerson + collectedNetWorthTaxPerPerson
    val grossEffectiveRate: Double get() = grossIncomeTaxPerPerson / segment.annualIncome
    val collectedEffectiveRate: Double get() = collectedIncomeTaxPerPerson / segment.annualIncome
    val grossNetWorthTaxRate: Double get() = rateOn(grossNetWorthTaxPerPerson, segment.netWorth)
    val collectedNetWorthTaxRate: Double
        get() = rateOn(collectedNetWorthTaxPerPerson, segment.netWorth)
}

private fun rateOn(tax: Double, base: Double): Double = if (base == 0.0) 0.0 else tax / base

data class RevenueProjection(
    val schedule: TaxSchedule,
    val population: Long,
    val segments: List<SegmentProjection>,
) {
    val grossRevenue: Double get() = segments.sumOf { it.grossTaxPerPerson * it.people }
    val collectedRevenue: Double get() = segments.sumOf { it.projectedRevenue }
    val grossEffectiveRate: Double get() = grossRevenue / segments.sumOf { it.segment.annualIncome * it.people }
    val collectedEffectiveRate: Double
        get() = collectedRevenue / segments.sumOf { it.segment.annualIncome * it.people }
    val taxDollarWeightedAvoidanceRate: Double
        get() = 1.0 - collectedRevenue / grossRevenue
}

/** A rounded, easy-to-edit population seed for schedule testing. */
const val syntheticPopulation: Long = 340_000_000L

val seedDemographics = listOf(
    DemographicSegment("lower income", .299971, 25_000.0, 5_000.0),
    DemographicSegment("working income", .35, 60_000.0, 75_000.0),
    DemographicSegment("middle income", .20, 125_000.0, 300_000.0),
    DemographicSegment("affluent", .10, 300_000.0, 2_000_000.0),
    DemographicSegment("high income", .045, 1_500_000.0, 15_000_000.0),
    DemographicSegment("ultra high income", .005, 10_000_000.0, 250_000_000.0),
    // A deliberately tiny tail makes a dollar-weighted average meaningful.
    DemographicSegment("mega income", .000029, 500_000_000.0, 1_000_000_000.0),
).also { segments ->
    require(segments.sumOf { it.populationShare } closeTo 1.0) { "Population shares must sum to 1" }
    segments.forEach {
        require(it.annualIncome > 0.0 && it.netWorth >= 0.0) { "Demographic values must be non-negative" }
        require(it.avoidanceRate in 0.0..0.95) { "Avoidance must be between 0 and .95" }
    }
}

fun TaxSchedule.taxFor(base: Double, brackets: List<TaxBracket>): Double {
    require(base >= 0.0) { "Tax base cannot be negative" }
    var previousBound = 0.0
    var remaining = base
    var tax = 0.0
    for (bracket in brackets) {
        val taxableInBracket = bracket.upperBound?.let { min(remaining, it - previousBound) } ?: remaining
        if (taxableInBracket <= 0.0) break
        tax += taxableInBracket * bracket.marginalRate
        remaining -= taxableInBracket
        if (bracket.upperBound != null) previousBound = bracket.upperBound
    }
    return tax
}

fun projectRevenue(
    schedule: TaxSchedule,
    population: Long = syntheticPopulation,
    demographics: List<DemographicSegment> = seedDemographics,
): RevenueProjection {
    require(population > 0) { "Population must be positive" }
    require(demographics.isNotEmpty()) { "At least one demographic segment is required" }
    require(demographics.sumOf { it.populationShare } closeTo 1.0) { "Population shares must sum to 1" }
    demographics.forEach {
        require(it.populationShare >= 0.0 && it.annualIncome > 0.0 && it.netWorth >= 0.0) {
            "Demographic shares, income, and net worth must be non-negative"
        }
        require(it.avoidanceRate in 0.0..0.95) { "Avoidance must be between 0 and .95" }
    }

    val projections = demographics.map { segment ->
        val people = (population * segment.populationShare).toLong()
        val grossIncomeTax = schedule.taxFor(segment.annualIncome, schedule.incomeBrackets)
        // Net worth is demographic context for the US seed, not itself a tax base.
        // Add a non-empty schedule.netWorthBrackets only for an explicit wealth-tax experiment.
        val grossNetWorthTax = schedule.taxFor(segment.netWorth, schedule.netWorthBrackets)
        val collectedIncomeTax = grossIncomeTax * (1.0 - segment.avoidanceRate)
        val collectedNetWorthTax = grossNetWorthTax * (1.0 - segment.avoidanceRate)
        SegmentProjection(
            segment,
            people,
            grossIncomeTax,
            grossNetWorthTax,
            collectedIncomeTax,
            collectedNetWorthTax,
            (collectedIncomeTax + collectedNetWorthTax) * people,
        )
    }
    return RevenueProjection(schedule, population, projections)
}

private infix fun Double.closeTo(expected: Double): Boolean = kotlin.math.abs(this - expected) < 0.000001

fun main() {
    val schedule = TaxSchedule(
        name = "illustrative progressive US income schedule",
        incomeBrackets = listOf(
            TaxBracket(30_000.0, .10),
            TaxBracket(100_000.0, .20),
            TaxBracket(250_000.0, .30),
            TaxBracket(1_000_000.0, .40),
            TaxBracket(null, .50),
        ),
    )

    val projection = projectRevenue(schedule)
    println("${schedule.name} (${projection.population} people)")
    println("Gross revenue:     $${projection.grossRevenue / 1_000_000_000.0}B")
    println("Collected revenue:  $${projection.collectedRevenue / 1_000_000_000.0}B")
    println("Gross effective:    ${projection.grossEffectiveRate * 100}%")
    println("Collected effective:${projection.collectedEffectiveRate * 100}%")
    println("Tax-dollar gap:     ${projection.taxDollarWeightedAvoidanceRate * 100}%")
    projection.segments.forEach { row ->
        val wealthRate = if (schedule.netWorthBrackets.isEmpty()) "not taxed" else
            "${row.collectedNetWorthTaxRate * 100}% effective"
        println("${row.segment.name}: income ${row.collectedEffectiveRate * 100}% effective, wealth $wealthRate")
    }
}

