package techcamp.giasu.service;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

/** Gắn vào Setting và CatalogItem: có thay đổi thì bỏ bộ nhớ đệm cấu hình và danh mục ngay. */
public class CacheBust {
    @PostPersist @PostUpdate @PostRemove
    public void changed(Object entity) { Core.bust(); }
}
