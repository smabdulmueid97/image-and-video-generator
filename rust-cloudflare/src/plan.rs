//! Pure segment-planning logic for the generator.
//!
//! This module has no Worker/Wasm dependencies so it can be unit-tested
//! natively with `cargo test`. The Worker entrypoint in `lib.rs` exposes it
//! over HTTP as `POST /api/plan`.

use serde::{Deserialize, Serialize};

/// Maximum target duration: 4 hours.
pub const MAX_TARGET_SECONDS: u64 = 14_400;
/// Minimum target duration.
pub const MIN_TARGET_SECONDS: u64 = 1;
/// Minimum segment duration.
pub const MIN_SEGMENT_SECONDS: u64 = 1;
/// Default segment duration the UI starts with.
pub const DEFAULT_SEGMENT_SECONDS: u64 = 10;

/// JSON body accepted by `POST /api/plan`.
#[derive(Debug, Clone, Copy, Deserialize, Serialize, PartialEq, Eq)]
pub struct PlanRequest {
    pub target_seconds: u64,
    pub segment_seconds: u64,
}

/// One planned segment of the final video.
#[derive(Debug, Clone, Copy, Deserialize, Serialize, PartialEq, Eq)]
pub struct Segment {
    /// 1-based segment number.
    pub index: u64,
    /// Offset of this segment in the final video, in seconds.
    pub start_seconds: u64,
    /// Duration of this segment. The last segment is trimmed so the
    /// segments add up to exactly `target_seconds`.
    pub duration_seconds: u64,
}

/// JSON body returned by `POST /api/plan`.
#[derive(Debug, Clone, Deserialize, Serialize, PartialEq, Eq)]
pub struct PlanResponse {
    pub target_seconds: u64,
    pub segment_seconds: u64,
    pub segment_count: u64,
    pub total_seconds: u64,
    pub last_segment_seconds: u64,
    pub segments: Vec<Segment>,
}

/// Validate a plan request and compute the segment plan.
///
/// Rules:
/// - `target_seconds` must be between 1 and [`MAX_TARGET_SECONDS`] (4 hours).
/// - `segment_seconds` must be at least 1. A segment longer than the target
///   is allowed and simply produces one trimmed segment.
pub fn compute_plan(request: PlanRequest) -> Result<PlanResponse, String> {
    let PlanRequest {
        target_seconds,
        segment_seconds,
    } = request;

    if target_seconds < MIN_TARGET_SECONDS {
        return Err("target_seconds must be greater than 0".to_string());
    }
    if target_seconds > MAX_TARGET_SECONDS {
        return Err(format!(
            "target_seconds must be at most {MAX_TARGET_SECONDS} (4 hours)"
        ));
    }
    if segment_seconds < MIN_SEGMENT_SECONDS {
        return Err("segment_seconds must be greater than 0".to_string());
    }

    let segment_count = target_seconds.div_ceil(segment_seconds);
    let mut segments = Vec::with_capacity(segment_count as usize);
    let mut start_seconds = 0u64;
    for index in 1..=segment_count {
        let remaining = target_seconds - start_seconds;
        let duration_seconds = remaining.min(segment_seconds);
        segments.push(Segment {
            index,
            start_seconds,
            duration_seconds,
        });
        start_seconds += duration_seconds;
    }

    let last_segment_seconds = segments
        .last()
        .map(|segment| segment.duration_seconds)
        .unwrap_or(0);

    Ok(PlanResponse {
        target_seconds,
        segment_seconds,
        segment_count,
        total_seconds: target_seconds,
        last_segment_seconds,
        segments,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn four_hours_in_ten_second_segments_is_1440_segments() {
        let plan = compute_plan(PlanRequest {
            target_seconds: 14_400,
            segment_seconds: 10,
        })
        .expect("4h plan should be valid");
        assert_eq!(plan.segment_count, 1_440);
        assert_eq!(plan.total_seconds, 14_400);
        assert_eq!(plan.last_segment_seconds, 10);
        assert_eq!(plan.segments.len(), 1_440);
        assert_eq!(plan.segments[0].start_seconds, 0);
        assert_eq!(plan.segments[1_439].start_seconds, 14_390);
    }

    #[test]
    fn last_segment_is_trimmed_to_hit_the_target_exactly() {
        let plan = compute_plan(PlanRequest {
            target_seconds: 25,
            segment_seconds: 10,
        })
        .expect("25s plan should be valid");
        assert_eq!(plan.segment_count, 3);
        let durations: Vec<u64> = plan.segments.iter().map(|s| s.duration_seconds).collect();
        assert_eq!(durations, vec![10, 10, 5]);
        assert_eq!(plan.last_segment_seconds, 5);
        assert_eq!(plan.segments[2].start_seconds, 20);
    }

    #[test]
    fn segment_longer_than_target_produces_one_segment() {
        let plan = compute_plan(PlanRequest {
            target_seconds: 8,
            segment_seconds: 10,
        })
        .expect("short plan should be valid");
        assert_eq!(plan.segment_count, 1);
        assert_eq!(plan.last_segment_seconds, 8);
    }

    #[test]
    fn rejects_zero_and_over_cap_inputs() {
        assert!(compute_plan(PlanRequest {
            target_seconds: 0,
            segment_seconds: 10,
        })
        .is_err());
        assert!(compute_plan(PlanRequest {
            target_seconds: 60,
            segment_seconds: 0,
        })
        .is_err());
        assert!(compute_plan(PlanRequest {
            target_seconds: MAX_TARGET_SECONDS + 1,
            segment_seconds: 10,
        })
        .is_err());
    }
}
