package com.example.demo.transfers.internal.application.usecases.trip;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registers a new trip on the supplier's transfer — from a start area to a target area at the given amount
 * (priced in the configuration's currency), on one of the transfer's active vehicles. When {@code roundTrip} is
 * set, both directions are registered in the same transaction (the return leg swaps the areas at the same price);
 * a round trip requires two different areas.
 */
@UseCase
public class RegisterTripUseCase extends SupplierTransferUseCase<RegisterTripUseCase.Command, Void> {

    public RegisterTripUseCase(SupplierTransferRepository repo) {
        super(repo);
    }

    public record Command(UUID supplierId, UUID vehicleId, UUID startArea, UUID targetArea, BigDecimal amount,
                          boolean roundTrip) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            if (command.roundTrip()) {
                transfer.registerRoundTrip(command.vehicleId(), command.startArea(), command.targetArea(),
                        command.amount());
            } else {
                transfer.registerTrip(command.vehicleId(), command.startArea(), command.targetArea(),
                        command.amount());
            }
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
