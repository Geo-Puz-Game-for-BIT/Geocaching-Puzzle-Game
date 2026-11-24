import SwaggerParser from '@apidevtools/swagger-parser';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { validateCampusContract } from './campus-contract.ts';

const openApiPath = fileURLToPath(new URL('../../docs/api/openapi.yaml', import.meta.url));
const fixturePath = fileURLToPath(new URL('../../docs/api/fixtures/campus-catalog.json', import.meta.url));
const androidCatalogPath = fileURLToPath(
  new URL(
    '../../android-app/app/src/main/java/com/bitse/geotreasure/core/model/LiangxiangTreasureCatalog.kt',
    import.meta.url,
  ),
);
const openApi = await SwaggerParser.dereference(openApiPath);
await SwaggerParser.validate(openApiPath);
const fixture = JSON.parse(readFileSync(fixturePath, 'utf8'));
const androidCatalog = readFileSync(androidCatalogPath, 'utf8');

function assert(condition, message) {
  if (!condition) {
    throw new Error(message);
  }
}

validateCampusContract(fixture, androidCatalog);

const puzzleProgress = openApi.components.schemas.PuzzleProgress;
const sectionItems = puzzleProgress.properties.sections;
assert(sectionItems.minItems === 3 && sectionItems.maxItems === 3, 'OpenAPI must require 3 sections');
assert(
  sectionItems.items.properties.rows.enum?.includes(2) &&
    sectionItems.items.properties.columns.enum?.includes(2),
  'OpenAPI must require 2x2 sections',
);
assert(
  sectionItems.items.properties.fragments.minItems === 4 &&
    sectionItems.items.properties.fragments.maxItems === 4,
  'OpenAPI must require four fragments per section',
);

const username = openApi.components.schemas.Username;
assert(
  username.pattern === '^[A-Za-z][A-Za-z0-9_]{2,19}$',
  'OpenAPI must freeze the confirmed username pattern',
);
assert(username['x-decision-status'] === 'confirmed', 'OpenAPI username decision must be confirmed');

const authData = openApi.components.schemas.AuthResponse.properties.data;
assert(authData.required.includes('token'), 'AuthResponse must require a session token');
assert(
  authData.properties.token.writeOnly !== true,
  'AuthResponse token must be returned in successful responses',
);
assert(
  openApi.components.schemas.Password.writeOnly === true,
  'Password must remain write-only',
);

const progress = openApi.components.schemas.ProgressData;
const progressPoint = progress.properties.explorationCenters.items.properties.point;
assert(
  progress.required.includes('nextCursor') &&
    progressPoint.required?.includes('latitude') &&
    progressPoint.required?.includes('longitude'),
  'ProgressData must expose paged exploration centers with nested points',
);
assert(
  progress.properties.puzzleSummaries.minItems === 1 &&
    progress.properties.puzzleSummaries.maxItems === 1,
  'ProgressData must expose exactly one canonical puzzle summary',
);

console.log('OpenAPI contract and canonical campus fixture are valid.');
