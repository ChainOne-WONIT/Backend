-- Run against the existing VARCHAR industry column before starting the
-- application version that maps Company.industry as an Industry enum.
-- Back up the database and review the distinct values before running UPDATE.
SELECT industry, COUNT(*) AS row_count
FROM company
GROUP BY industry
ORDER BY row_count DESC;

-- Map the previous display strings to the Industry enum names.
-- The former generic "제조업" value is classified as OTHER_MANUFACTURING.
-- If that classification is unsuitable for your data, adjust it before running.
UPDATE company
SET industry = CASE TRIM(industry)
    WHEN '자동차 부품 제조' THEN 'AUTO_PARTS'
    WHEN '금속 가공' THEN 'METAL_PROCESSING'
    WHEN '도금·표면처리' THEN 'PLATING_SURFACE_TREATMENT'
    WHEN '소재 절단' THEN 'MATERIAL_CUTTING'
    WHEN '플라스틱 사출' THEN 'PLASTIC_INJECTION'
    WHEN '전장 부품' THEN 'ELECTRONIC_PARTS'
    WHEN '기타 제조' THEN 'OTHER_MANUFACTURING'
    WHEN '제조업' THEN 'OTHER_MANUFACTURING'
    ELSE industry
END
WHERE TRIM(industry) IN (
    '자동차 부품 제조', '금속 가공', '도금·표면처리', '소재 절단',
    '플라스틱 사출', '전장 부품', '기타 제조', '제조업'
);

-- This query must return no rows before starting the new application.
-- MySQL string comparisons can be case-insensitive, so use BINARY here.
SELECT industry, COUNT(*) AS row_count
FROM company
WHERE industry IS NOT NULL
  AND BINARY industry NOT IN (
      'AUTO_PARTS', 'METAL_PROCESSING', 'PLATING_SURFACE_TREATMENT',
      'MATERIAL_CUTTING', 'PLASTIC_INJECTION', 'ELECTRONIC_PARTS',
      'OTHER_MANUFACTURING'
  )
GROUP BY industry;
