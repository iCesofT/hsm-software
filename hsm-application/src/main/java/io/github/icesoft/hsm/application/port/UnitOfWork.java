package io.github.icesoft.hsm.application.port;

import java.util.function.Supplier;

public interface UnitOfWork {

    <T> T inTransaction(Supplier<T> work);

    <T> T inNewTransaction(Supplier<T> work);
}
