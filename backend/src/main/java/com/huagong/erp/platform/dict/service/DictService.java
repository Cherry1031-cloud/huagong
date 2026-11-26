package com.huagong.erp.platform.dict.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.dict.dto.DictItemRequest;
import com.huagong.erp.platform.dict.dto.DictTypeQuery;
import com.huagong.erp.platform.dict.dto.DictTypeRequest;
import com.huagong.erp.platform.dict.entity.SysDictItem;
import com.huagong.erp.platform.dict.entity.SysDictType;
import com.huagong.erp.platform.dict.mapper.SysDictItemMapper;
import com.huagong.erp.platform.dict.mapper.SysDictTypeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class DictService {

    private final SysDictTypeMapper typeMapper;
    private final SysDictItemMapper itemMapper;
    private final Map<String, List<SysDictItem>> itemCache = new ConcurrentHashMap<>();

    public PageResult<SysDictType> pageTypes(DictTypeQuery query) {
        var wrapper = Wrappers.<SysDictType>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysDictType::getType, keyword).or().like(SysDictType::getName, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysDictType::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysDictType::getType);

        Page<SysDictType> page = typeMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<SysDictType> allTypes() {
        return typeMapper.selectList(Wrappers.<SysDictType>lambdaQuery()
                .eq(SysDictType::getStatus, 1)
                .orderByAsc(SysDictType::getType));
    }

    @Transactional
    public Long createType(DictTypeRequest request) {
        ensureTypeUnique(request.type(), null);
        SysDictType type = new SysDictType();
        type.setType(request.type());
        type.setName(request.name());
        type.setStatus(request.status() == null ? 1 : request.status());
        type.setRemark(request.remark());
        typeMapper.insert(type);
        return type.getId();
    }

    @Transactional
    public void updateType(Long id, DictTypeRequest request) {
        SysDictType type = requireType(id);
        ensureTypeUnique(request.type(), id);
        String oldType = type.getType();
        type.setType(request.type());
        type.setName(request.name());
        type.setStatus(request.status() == null ? 1 : request.status());
        type.setRemark(request.remark());
        typeMapper.updateById(type);
        invalidate(oldType);
        invalidate(request.type());
    }

    @Transactional
    public void deleteType(Long id) {
        SysDictType type = requireType(id);
        Long items = itemMapper.selectCount(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getType, type.getType()));
        if (items != null && items > 0) {
            throw BizException.conflict("字典类型下存在字典项，不能删除");
        }
        typeMapper.deleteById(id);
        invalidate(type.getType());
    }

    public List<SysDictItem> items(String type, boolean enabledOnly) {
        String key = type + (enabledOnly ? ":enabled" : ":all");
        return itemCache.computeIfAbsent(key, ignored -> loadItems(type, enabledOnly));
    }

    public List<SysDictItem> enabledItems(String type) {
        return items(type, true);
    }

    @Transactional
    public Long createItem(DictItemRequest request) {
        ensureItemUnique(request.type(), request.value(), null);
        SysDictItem item = new SysDictItem();
        apply(item, request);
        itemMapper.insert(item);
        invalidate(request.type());
        return item.getId();
    }

    @Transactional
    public void updateItem(Long id, DictItemRequest request) {
        SysDictItem item = requireItem(id);
        ensureItemUnique(request.type(), request.value(), id);
        String oldType = item.getType();
        apply(item, request);
        itemMapper.updateById(item);
        invalidate(oldType);
        invalidate(request.type());
    }

    @Transactional
    public void deleteItem(Long id) {
        SysDictItem item = requireItem(id);
        itemMapper.deleteById(id);
        invalidate(item.getType());
    }

    private List<SysDictItem> loadItems(String type, boolean enabledOnly) {
        return itemMapper.selectList(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getType, type)
                .eq(enabledOnly, SysDictItem::getStatus, 1)
                .orderByAsc(SysDictItem::getSort)
                .orderByAsc(SysDictItem::getId));
    }

    private SysDictType requireType(Long id) {
        SysDictType type = typeMapper.selectById(id);
        if (type == null) {
            throw BizException.notFound("字典类型不存在");
        }
        return type;
    }

    private SysDictItem requireItem(Long id) {
        SysDictItem item = itemMapper.selectById(id);
        if (item == null) {
            throw BizException.notFound("字典项不存在");
        }
        return item;
    }

    private void ensureTypeUnique(String type, Long excludeId) {
        Long count = typeMapper.selectCount(Wrappers.<SysDictType>lambdaQuery()
                .eq(SysDictType::getType, type)
                .ne(excludeId != null, SysDictType::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("字典类型已存在");
        }
    }

    private void ensureItemUnique(String type, String value, Long excludeId) {
        Long count = itemMapper.selectCount(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getType, type)
                .eq(SysDictItem::getValue, value)
                .ne(excludeId != null, SysDictItem::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("字典值已存在");
        }
    }

    private void apply(SysDictItem item, DictItemRequest request) {
        item.setType(request.type());
        item.setLabel(request.label());
        item.setValue(request.value());
        item.setSort(request.sort() == null ? 0 : request.sort());
        item.setColor(request.color());
        item.setStatus(request.status() == null ? 1 : request.status());
        item.setRemark(request.remark());
    }

    private void invalidate(String type) {
        if (Objects.isNull(type)) {
            return;
        }
        itemCache.keySet().removeIf(key -> key.startsWith(type + ":"));
    }
}
