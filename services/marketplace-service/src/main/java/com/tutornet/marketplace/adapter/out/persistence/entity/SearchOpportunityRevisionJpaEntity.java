package com.tutornet.marketplace.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "marketplace_search_opportunity_revision")
public class SearchOpportunityRevisionJpaEntity {
    @Id
    private UUID opportunityId;

    @Column(nullable = false)
    private long revision;

    protected SearchOpportunityRevisionJpaEntity() {}

    public SearchOpportunityRevisionJpaEntity(UUID opportunityId) {
        this.opportunityId = opportunityId;
        this.revision = 0;
    }

    public long nextRevision() {
        revision++;
        return revision;
    }
}
