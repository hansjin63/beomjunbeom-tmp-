package com.popupdrop.domain.order.dto;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record OrderCreateRequest(
    @NotNull @Positive Long popupId,
    @NotBlank @Size(max = 100) String idempotencyKey,
    @NotBlank @Size(max = 255) String address,
    @NotEmpty List<@NotNull @Valid Item> items
) {
    public record Item(@NotNull @Positive Long productId, @Positive int quantity) {
    }

    public void validateDistinctProducts() {
        Set<Long> productIds = new HashSet<>();
        for (Item item : items) {
            if (!productIds.add(item.productId())) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "같은 상품은 한 번만 담을 수 있습니다");
            }
        }
    }
}
