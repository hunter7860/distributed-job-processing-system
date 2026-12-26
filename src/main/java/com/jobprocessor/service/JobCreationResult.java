
package com.jobprocessor.service;

import com.jobprocessor.entity.Job;

public record JobCreationResult(
        Job job,
        boolean created
) {
}
