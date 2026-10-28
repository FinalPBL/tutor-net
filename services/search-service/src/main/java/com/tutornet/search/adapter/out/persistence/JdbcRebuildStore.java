package com.tutornet.search.adapter.out.persistence;

import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.application.port.out.RebuildStore;
import com.tutornet.search.domain.*;
import java.sql.*;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

public class JdbcRebuildStore implements RebuildStore {
    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public JdbcRebuildStore(DataSource dataSource, TransactionTemplate transactions, Clock clock) {
        this.dataSource = dataSource;
        this.jdbc = new JdbcTemplate(dataSource);
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public <T> T locked(IndexType type, Supplier<T> work) {
        return transactions.execute(status -> {
            jdbc.queryForObject("SELECT pg_advisory_xact_lock(41320, ?)", Object.class, type.ordinal());
            return work.get();
        });
    }

    @Override
    public RebuildJob enqueue(IndexType type, String source, String target, UUID id) {
        try {
            jdbc.update(
                    """
                INSERT INTO search_index_rebuilds(id,index_type,source_index,target_index,status,created_at,updated_at)
                VALUES (?,?,?,?, 'QUEUED',?,?)
                """,
                    id,
                    type.name(),
                    source,
                    target,
                    Timestamp.from(clock.instant()),
                    Timestamp.from(clock.instant()));
        } catch (DuplicateKeyException e) {
            throw new SearchFailure(409, "REBUILD_ACTIVE", "An active rebuild already exists for this index type");
        }
        return find(id).orElseThrow();
    }

    @Override
    public Optional<RebuildJob> find(UUID id) {
        return jdbc.query("SELECT * FROM search_index_rebuilds WHERE id=?", this::row, id).stream()
                .findFirst();
    }

    @Override
    public List<RebuildJob> list(IndexType type, RebuildJob.Status status, int page, int size) {
        var sql = new StringBuilder("SELECT * FROM search_index_rebuilds WHERE 1=1");
        var args = new ArrayList<Object>();
        if (type != null) {
            sql.append(" AND index_type=?");
            args.add(type.name());
        }
        if (status != null) {
            sql.append(" AND status=?");
            args.add(status.name());
        }
        sql.append(" ORDER BY created_at DESC,id LIMIT ? OFFSET ?");
        args.add(size);
        args.add((long) page * size);
        return jdbc.query(sql.toString(), this::row, args.toArray());
    }

    @Override
    public List<RebuildJob> activeJobs(IndexType type) {
        return jdbc.query("""
            SELECT * FROM search_index_rebuilds
            WHERE index_type=? AND status IN ('RUNNING','VERIFYING','SWITCHING')
            """, this::row, type.name());
    }

    @Override
    public void transition(UUID id, RebuildJob.Status status, long processed, long failed, String error) {
        transactions.executeWithoutResult(tx -> {
            var previous =
                    jdbc.query("SELECT * FROM search_index_rebuilds WHERE id=? FOR UPDATE", this::row, id).stream()
                            .findFirst()
                            .orElseThrow();
            var before = previous.status();
            boolean terminal = before == RebuildJob.Status.SUCCEEDED || before == RebuildJob.Status.FAILED;
            if (terminal) {
                if (before == status) return;
                throw new IllegalStateException("Terminal rebuild cannot transition");
            }
            boolean valid = before == status
                    || status == RebuildJob.Status.FAILED
                    || (before == RebuildJob.Status.QUEUED && status == RebuildJob.Status.RUNNING)
                    || (before == RebuildJob.Status.RUNNING && status == RebuildJob.Status.VERIFYING)
                    || (before == RebuildJob.Status.VERIFYING && status == RebuildJob.Status.SWITCHING)
                    || (before == RebuildJob.Status.SWITCHING && status == RebuildJob.Status.SUCCEEDED);
            if (!valid) throw new IllegalStateException("Invalid rebuild transition");
            var now = Timestamp.from(clock.instant());
            boolean finished = status == RebuildJob.Status.SUCCEEDED || status == RebuildJob.Status.FAILED;
            jdbc.update(
                    """
                UPDATE search_index_rebuilds SET status=?, processed_documents=?, failed_documents=?,
                error_message=?, started_at=CASE WHEN ?='RUNNING' THEN COALESCE(started_at,?) ELSE started_at END,
                completed_at=?, updated_at=? WHERE id=?
                """, status.name(), processed, failed, error, status.name(), now, finished ? now : null, now, id);
        });
    }

    @Override
    public void runOne(IndexType type, Consumer<RebuildJob> worker) {
        try (Connection connection = dataSource.getConnection()) {
            boolean acquired;
            try (var statement = connection.prepareStatement("SELECT pg_try_advisory_lock(41321, ?)")) {
                statement.setInt(1, type.ordinal());
                try (var result = statement.executeQuery()) {
                    result.next();
                    acquired = result.getBoolean(1);
                }
            }
            if (!acquired) return;
            try {
                var pending = jdbc.query("""
                    SELECT * FROM search_index_rebuilds WHERE index_type=?
                    AND status IN ('QUEUED','RUNNING','VERIFYING','SWITCHING') ORDER BY created_at LIMIT 1
                    """, this::row, type.name());
                if (!pending.isEmpty()) worker.accept(pending.getFirst());
            } finally {
                try (var statement = connection.prepareStatement("SELECT pg_advisory_unlock(41321, ?)")) {
                    statement.setInt(1, type.ordinal());
                    statement.execute();
                }
            }
        } catch (SQLException e) {
            throw SearchFailure.unavailable("REBUILD_DATABASE_UNAVAILABLE");
        }
    }

    private RebuildJob row(ResultSet rs, int row) throws SQLException {
        return new RebuildJob(
                rs.getObject("id", UUID.class),
                IndexType.valueOf(rs.getString("index_type")),
                rs.getString("source_index"),
                rs.getString("target_index"),
                RebuildJob.Status.valueOf(rs.getString("status")),
                rs.getLong("processed_documents"),
                rs.getLong("failed_documents"),
                instant(rs, "started_at"),
                instant(rs, "completed_at"),
                rs.getString("error_message"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
