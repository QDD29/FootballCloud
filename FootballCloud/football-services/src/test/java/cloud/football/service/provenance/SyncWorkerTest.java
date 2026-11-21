package cloud.football.service.provenance;

import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class SyncWorkerTest {
    @Test
    public void progressPrecedesDeliveryOfTheSameSource() throws Exception {
        List<String> events = new ArrayList<>();
        ObjectNode source = Json.MAPPER.createObjectNode();
        SyncWorker worker = worker(new FplClient() {
            @Override
            public ObjectNode download(Progress progress) {
                progress.update(1, 2);
                progress.update(2, 2);
                return source;
            }
        }, new SyncStore() {
            @Override
            public void progress(String id, int done, int total) {
                events.add(id + " " + done + "/" + total);
            }

            @Override
            public void fetched(String id, ObjectNode fetched) {
                assertSame(source, fetched);
                events.add(id + " fetched");
            }
        });

        worker.execute("fixture");

        assertEquals(Arrays.asList("fixture 1/2", "fixture 2/2", "fixture fetched"), events);
    }

    @Test
    public void onlyFailuresWithAnIoCauseAreClassifiedAsNetworkFailures() throws Exception {
        assertFailure(new IllegalStateException(new IOException("fixture network failure")), true);
        assertFailure(new IllegalStateException("fixture validation failure"), false);
    }

    private static void assertFailure(RuntimeException failure, boolean network) throws Exception {
        List<Boolean> failures = new ArrayList<>();
        SyncWorker worker = worker(new FplClient() {
            @Override
            public ObjectNode download(Progress progress) {
                throw failure;
            }
        }, new SyncStore() {
            @Override
            public void failed(String id, boolean networkFailure) {
                assertEquals("fixture", id);
                failures.add(networkFailure);
            }
        });

        worker.execute("fixture");

        assertEquals(Collections.singletonList(network), failures);
    }

    private static SyncWorker worker(FplClient client, SyncStore store) throws Exception {
        SyncWorker worker = new SyncWorker();
        Field clientField = SyncWorker.class.getDeclaredField("client");
        clientField.setAccessible(true);
        clientField.set(worker, client);
        Field storeField = SyncWorker.class.getDeclaredField("store");
        storeField.setAccessible(true);
        storeField.set(worker, store);
        return worker;
    }
}
