package mutestudio.mutestudio.repository;

import mutestudio.mutestudio.model.AuctionLot;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface LotRepository {

    void initialize();

    List<AuctionLot> loadAll();

    boolean saveNow(AuctionLot lot);

    boolean deleteNow(long id);

    CompletableFuture<Void> save(AuctionLot lot);

    CompletableFuture<Void> saveAll(Collection<AuctionLot> lots);

    CompletableFuture<Void> delete(long id);
}
