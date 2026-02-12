package io.github.rylxes.audit.mongodb;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Reactive MongoDB {@link AuditRepository} implementation.
 */
@Slf4j
public class MongoAuditRepository implements AuditRepository {

    private final ReactiveMongoTemplate mongoTemplate;
    private final String collectionName;

    public MongoAuditRepository(ReactiveMongoTemplate mongoTemplate, String collectionName) {
        this.mongoTemplate = mongoTemplate;
        this.collectionName = collectionName != null ? collectionName : "audit_events";
    }

    @Override
    public Mono<AuditEvent> save(AuditEvent event) {
        return mongoTemplate.save(event, collectionName);
    }

    @Override
    public Flux<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, String subjectId) {
        Query query = Query.query(
                Criteria.where("subjectType").is(subjectType)
                        .and("subjectId").is(subjectId))
                .with(Sort.by(Sort.Direction.DESC, "timestamp"));
        return mongoTemplate.find(query, AuditEvent.class, collectionName);
    }

    @Override
    public Flux<AuditEvent> findByCauserId(String causerId) {
        Query query = Query.query(Criteria.where("causerId").is(causerId))
                .with(Sort.by(Sort.Direction.DESC, "timestamp"));
        return mongoTemplate.find(query, AuditEvent.class, collectionName);
    }

    @Override
    public Flux<AuditEvent> findByLogName(String logName) {
        Query query = Query.query(Criteria.where("logName").is(logName))
                .with(Sort.by(Sort.Direction.DESC, "timestamp"));
        return mongoTemplate.find(query, AuditEvent.class, collectionName);
    }

    @Override
    public Flux<AuditEvent> findByBatchUuid(String batchUuid) {
        Query query = Query.query(Criteria.where("batchUuid").is(batchUuid))
                .with(Sort.by(Sort.Direction.ASC, "timestamp"));
        return mongoTemplate.find(query, AuditEvent.class, collectionName);
    }

    @Override
    public Flux<AuditEvent> findByAction(AuditAction action) {
        Query query = Query.query(Criteria.where("action").is(action.name()))
                .with(Sort.by(Sort.Direction.DESC, "timestamp"));
        return mongoTemplate.find(query, AuditEvent.class, collectionName);
    }

    @Override
    public Flux<AuditEvent> findByTimestampBetween(Instant from, Instant to) {
        Query query = Query.query(Criteria.where("timestamp").gte(from).lte(to))
                .with(Sort.by(Sort.Direction.DESC, "timestamp"));
        return mongoTemplate.find(query, AuditEvent.class, collectionName);
    }

    @Override
    public Flux<AuditEvent> findAll(int page, int size) {
        Query query = new Query()
                .with(Sort.by(Sort.Direction.DESC, "timestamp"))
                .skip((long) page * size)
                .limit(size);
        return mongoTemplate.find(query, AuditEvent.class, collectionName);
    }

    @Override
    public Mono<Long> count() {
        return mongoTemplate.count(new Query(), collectionName);
    }

    @Override
    public Mono<Long> deleteByTimestampBefore(Instant before) {
        Query query = Query.query(Criteria.where("timestamp").lt(before));
        return mongoTemplate.remove(query, collectionName).map(result -> result.getDeletedCount());
    }
}
