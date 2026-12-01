package io.arconia.opentelemetry.autoconfigure.metrics.exporter;

import io.opentelemetry.sdk.metrics.Aggregation;

/**
 * The strategy for the aggregation of histograms.
 */
public enum HistogramAggregationStrategy {

    /**
     * Uses a base-2 exponential strategy to compress bucket boundaries
     * and an integer scale parameter to manage the histogram resolution.
     * @see Aggregation#base2ExponentialBucketHistogram()
     */
    BASE2_EXPONENTIAL_BUCKET_HISTOGRAM,

    /**
     * Uses a pre-defined, fixed bucketing strategy to establish histogram bucket boundaries.
     * @see Aggregation#explicitBucketHistogram()
     */
    EXPLICIT_BUCKET_HISTOGRAM

}
